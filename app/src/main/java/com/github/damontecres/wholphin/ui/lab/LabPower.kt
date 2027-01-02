package com.github.damontecres.wholphin.ui.lab

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.core.DataStore
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.LabSleepPc
import com.github.damontecres.wholphin.services.LabWakePc
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.services.SetupNavigationManager
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.preferences.StringInput
import com.github.damontecres.wholphin.ui.preferences.StringInputDialog
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

enum class LabPowerPhase { IDLE, CHECKING, WAKING, NO_ANSWER, WAKE_FAILED }

data class LabPowerState(
    val phase: LabPowerPhase = LabPowerPhase.IDLE,
    /** Server whose hardware address has to be typed first */
    val askAddressFor: String? = null,
) {
    val busy get() = phase == LabPowerPhase.CHECKING || phase == LabPowerPhase.WAKING
}

/** Wake and sleep for the PC. [wake] and [sleep] run only when their button is pressed. */
@HiltViewModel
class LabPowerViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val wakePc: LabWakePc,
        private val sleepPc: LabSleepPc,
        private val serverRepository: ServerRepository,
        private val preferences: DataStore<AppPreferences>,
        private val navigationManager: NavigationManager,
        private val setupNavigationManager: SetupNavigationManager,
    ) : ViewModel() {
        private val _state = MutableStateFlow(LabPowerState())
        val state: StateFlow<LabPowerState> = _state

        /** Sends nothing, see [LabWakePc.learnMac] */
        fun learnAddress(serverUrl: String) {
            viewModelScope.launchIO { wakePc.learnMac(serverUrl) }
        }

        /** Keeps looking for a while, for when only the TV's own network was late. Sends no wake packet. */
        fun watch(serverUrl: String) {
            viewModelScope.launchIO {
                if (wakePc.isServerUp(serverUrl, 30.seconds)) openApp()
            }
        }

        fun retry(serverUrl: String) {
            if (_state.value.busy) return
            _state.update { LabPowerState(LabPowerPhase.CHECKING) }
            viewModelScope.launchIO {
                val up = wakePc.isServerUp(serverUrl)
                _state.update { it.copy(phase = if (up) LabPowerPhase.IDLE else LabPowerPhase.NO_ANSWER) }
                if (up) openApp()
            }
        }

        fun wake(serverUrl: String) {
            if (_state.value.busy) return
            _state.update { LabPowerState(LabPowerPhase.WAKING) }
            viewModelScope.launchIO {
                when (wakePc.wake(serverUrl)) {
                    LabWakePc.Result.NEEDS_ADDRESS -> {
                        _state.update { LabPowerState(askAddressFor = serverUrl) }
                    }

                    LabWakePc.Result.NO_ANSWER -> {
                        _state.update { LabPowerState(LabPowerPhase.WAKE_FAILED) }
                    }

                    LabWakePc.Result.ALREADY_ON, LabWakePc.Result.AWAKE -> {
                        showToast(context, context.getString(R.string.lab_wake_done))
                        openApp()
                        _state.update { LabPowerState() }
                    }
                }
            }
        }

        fun saveAddress(
            serverUrl: String,
            text: String,
        ) {
            if (wakePc.saveMac(serverUrl, text)) {
                dismissAddress()
                wake(serverUrl)
            } else {
                viewModelScope.launchIO { showToast(context, context.getString(R.string.lab_wake_bad_address)) }
            }
        }

        fun dismissAddress() = _state.update { it.copy(askAddressFor = null) }

        /** Call only after the person confirmed */
        fun sleep(server: JellyfinServer) {
            viewModelScope.launchIO {
                when (sleepPc.sleep(server.url)) {
                    LabSleepPc.Result.GOING_TO_SLEEP -> {
                        withContext(WholphinDispatchers.Main) {
                            setupNavigationManager.navigateTo(SetupDestination.LabOffline(server, asleep = true))
                        }
                    }

                    LabSleepPc.Result.NOT_SET_UP -> {
                        showToast(context, context.getString(R.string.lab_sleep_not_set_up))
                    }

                    LabSleepPc.Result.FAILED -> {
                        showToast(context, context.getString(R.string.lab_sleep_failed))
                    }
                }
            }
        }

        /** The server answers: open the app the same way as a normal start. */
        private suspend fun openApp() {
            // The port can be open a moment before the server is ready to sign in
            repeat(SIGN_IN_TRIES) { attempt ->
                try {
                    val auto = preferences.data.first().signInAutomatically
                    val current = serverRepository.current.value
                    val destination =
                        if (auto && current != null && !current.user.isProtected) {
                            SetupDestination.AppContent(current)
                        } else if (auto) {
                            serverRepository.restoreLastSession().destination
                        } else {
                            serverRepository.getMostRecentServer().destination
                        }
                    withContext(WholphinDispatchers.Main) {
                        navigationManager.reloadHome()
                        setupNavigationManager.navigateTo(destination)
                    }
                    return
                } catch (ex: Exception) {
                    Timber.w(ex, "Sign in attempt %s failed", attempt + 1)
                    kotlinx.coroutines.delay(3.seconds)
                }
            }
            _state.update { LabPowerState(LabPowerPhase.NO_ANSWER) }
        }

        private companion object {
            const val SIGN_IN_TRIES = 5
        }
    }

/** Waits for the first frame: a button that gets focus earlier never shows its highlight. */
@Composable
private fun LabFirstFocus(focus: FocusRequester) =
    LaunchedEffect(Unit) {
        repeat(2) { withFrameNanos { } }
        focus.tryRequestFocus()
    }

/** First page when the PC is off or asleep: says so and offers to wake it. */
@Composable
fun LabOfflinePage(
    server: JellyfinServer,
    asleep: Boolean,
    modifier: Modifier = Modifier,
    viewModel: LabPowerViewModel = hiltViewModel(key = "offline_${server.id}"),
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(server.url, asleep) { if (!asleep) viewModel.watch(server.url) }
    LabOfflineContent(
        asleep = asleep,
        phase = state.phase,
        onWake = { viewModel.wake(server.url) },
        onRetry = { viewModel.retry(server.url) },
        modifier = modifier,
    )
    state.askAddressFor?.let { url ->
        LabWakeAddressDialog(onSave = { viewModel.saveAddress(url, it) }, onDismiss = viewModel::dismissAddress)
    }
}

@Composable
fun LabOfflineContent(
    asleep: Boolean,
    phase: LabPowerPhase,
    onWake: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    wakeFocus: FocusRequester = remember { FocusRequester() },
) {
    LabFirstFocus(wakeFocus)
    val message =
        when (phase) {
            LabPowerPhase.WAKE_FAILED -> R.string.lab_wake_failed
            LabPowerPhase.NO_ANSWER -> R.string.lab_offline_still
            else -> if (asleep) R.string.lab_asleep_body else R.string.lab_offline_body
        }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        modifier = modifier,
    ) {
        Icon(
            if (asleep) LabIcons.Sleep else LabIcons.Power,
            contentDescription = null,
            tint = LabColors.Accent,
            modifier = Modifier.size(44.dp),
        )
        Text(
            stringResource(if (asleep) R.string.lab_asleep_title else R.string.lab_offline_title),
            fontSize = 28.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.SemiBold,
            color = LabColors.Text,
        )
        Text(
            stringResource(message),
            fontSize = 16.sp,
            lineHeight = 23.sp,
            color = LabColors.TextSoft,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(460.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            LabButton(
                text = stringResource(if (phase == LabPowerPhase.WAKING) R.string.lab_wake_waiting else R.string.lab_wake),
                onClick = onWake,
                modifier = Modifier.focusRequester(wakeFocus),
            )
            LabButton(
                text = stringResource(if (phase == LabPowerPhase.CHECKING) R.string.lab_offline_checking else R.string.lab_offline_retry),
                onClick = onRetry,
            )
        }
    }
}

/** Second step of "Sleep PC": the focus is on the confirm button, so OK again puts the PC to sleep. */
@Composable
fun LabSleepDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = BasicDialog(onDismissRequest = onDismiss) { LabSleepDialogContent(onConfirm, onDismiss) }

@Composable
fun LabSleepDialogContent(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val confirmFocus = remember { FocusRequester() }
    LabFirstFocus(confirmFocus)
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.padding(24.dp).width(380.dp),
    ) {
        Text(
            stringResource(R.string.lab_sleep_title),
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = LabColors.Text,
        )
        Text(stringResource(R.string.lab_sleep_body), fontSize = 15.sp, lineHeight = 21.sp, color = LabColors.TextSoft)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
            LabButton(stringResource(R.string.lab_sleep_confirm), onConfirm, Modifier.focusRequester(confirmFocus))
            LabButton(stringResource(R.string.cancel), onDismiss)
        }
    }
}

/** Only for TVs that hide the neighbour table, or before the first connection. */
@Composable
private fun LabWakeAddressDialog(
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) = StringInputDialog(
    input =
        StringInput(
            title = stringResource(R.string.lab_wake_address),
            value = null,
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
            onSubmit = onSave,
        ),
    onSave = onSave,
    onDismissRequest = onDismiss,
)
