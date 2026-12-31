package com.github.damontecres.wholphin.ui.lab

import android.content.Context
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.LabWakePc
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SetupNavigationManager
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.preferences.StringInput
import com.github.damontecres.wholphin.ui.preferences.StringInputDialog
import com.github.damontecres.wholphin.ui.showToast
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

data class LabWakeState(
    val waking: Boolean = false,
    /** Server whose hardware address has to be typed first */
    val askAddressFor: String? = null,
)

/** The "Wake PC" button. [wake] runs only when the button is pressed. */
@HiltViewModel
class LabWakeViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val wakePc: LabWakePc,
        private val serverRepository: ServerRepository,
        private val preferences: DataStore<AppPreferences>,
        private val navigationManager: NavigationManager,
        private val setupNavigationManager: SetupNavigationManager,
    ) : ViewModel() {
        private val _state = MutableStateFlow(LabWakeState())
        val state: StateFlow<LabWakeState> = _state

        /** Sends nothing, see [LabWakePc.learnMac] */
        fun learnAddress(serverUrl: String) {
            viewModelScope.launchIO { wakePc.learnMac(serverUrl) }
        }

        fun wake(serverUrl: String) {
            if (_state.value.waking) return
            _state.update { LabWakeState(waking = true) }
            viewModelScope.launchIO {
                try {
                    when (wakePc.wake(serverUrl)) {
                        LabWakePc.Result.NEEDS_ADDRESS -> {
                            _state.update { it.copy(askAddressFor = serverUrl) }
                        }

                        LabWakePc.Result.NO_ANSWER -> {
                            showToast(context, context.getString(R.string.lab_wake_failed))
                        }

                        LabWakePc.Result.ALREADY_ON -> {
                            showToast(context, context.getString(R.string.lab_wake_already_on))
                            openApp()
                        }

                        LabWakePc.Result.AWAKE -> {
                            showToast(context, context.getString(R.string.lab_wake_done))
                            openApp()
                        }
                    }
                } finally {
                    _state.update { it.copy(waking = false) }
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

        /** The server answers again: load the home page, or sign in if the app is still at the server list. */
        private suspend fun openApp() {
            if (serverRepository.current.value != null) {
                withContext(WholphinDispatchers.Main) { navigationManager.reloadHome() }
                return
            }
            try {
                val session =
                    if (preferences.data.first().signInAutomatically) {
                        serverRepository.restoreLastSession()
                    } else {
                        serverRepository.getMostRecentServer()
                    }
                withContext(WholphinDispatchers.Main) { setupNavigationManager.navigateTo(session.destination) }
            } catch (ex: Exception) {
                // The port is open but the server is still starting: the server list can be retried
                Timber.w(ex, "Could not sign in after waking the PC")
            }
        }
    }

@Composable
fun LabWakeState.label(): String = stringResource(if (waking) R.string.lab_wake_waiting else R.string.lab_wake)

/** Pill button for the server list, shown when the server does not answer. */
@Composable
fun LabWakeButton(
    serverUrl: String,
    viewModel: LabWakeViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    LabButton(state.label(), { viewModel.wake(serverUrl) }, modifier, active = state.waking)
    LabWakeAddressDialog(viewModel)
}

/** Only for TVs that hide the neighbour table, or before the first connection. */
@Composable
fun LabWakeAddressDialog(viewModel: LabWakeViewModel) {
    val state by viewModel.state.collectAsState()
    val serverUrl = state.askAddressFor ?: return
    val save = { text: String -> viewModel.saveAddress(serverUrl, text) }
    StringInputDialog(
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
                onSubmit = save,
            ),
        onSave = save,
        onDismissRequest = viewModel::dismissAddress,
    )
}
