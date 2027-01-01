package com.github.damontecres.wholphin.ui.lab

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.MediaRequest
import com.github.damontecres.wholphin.api.seerr.model.RequestPostRequest
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.util.LabHidden
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.UUID

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LabEntryPoint {
    fun watchLater(): LabWatchLaterService

    fun seerrService(): SeerrService
}

/**
 * Wholphin Lab: long-press actions shared by library and suggestion cards:
 * watch later, hide, request and cancel request.
 */
object LabActions {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun entry(context: Context) = EntryPointAccessors.fromApplication(context.applicationContext, LabEntryPoint::class.java)

    private suspend fun toast(
        context: Context,
        text: String,
    ) = withContext(Dispatchers.Main) { Toast.makeText(context.applicationContext, text, Toast.LENGTH_SHORT).show() }

    fun isInWatchLater(
        context: Context,
        tmdbId: Int?,
    ): Boolean = tmdbId != null && tmdbId in entry(context).watchLater().ids.value

    fun watchLaterIds(context: Context) = entry(context).watchLater().ids

    fun loadWatchLater(context: Context) {
        scope.launch { entry(context).watchLater().ensureLoaded() }
    }

    fun toggleWatchLater(
        context: Context,
        tmdbId: Int?,
        type: SeerrItemType,
        title: String?,
    ) {
        if (tmdbId == null) {
            scope.launch { toast(context, "This title has no TMDB id, so it can't go to Watch later") }
            return
        }
        scope.launch {
            try {
                val added = entry(context).watchLater().toggle(tmdbId, type, title)
                toast(context, if (added) "Added to Watch later" else "Removed from Watch later")
            } catch (ex: Exception) {
                Timber.w(ex, "Watch later failed")
                toast(context, "Couldn't update Watch later (is Seerr set up in Settings?)")
            }
        }
    }

    /** Adds without toggling (used after a request). Errors are ignored. */
    fun addToWatchLater(
        context: Context,
        tmdbId: Int?,
        type: SeerrItemType,
        title: String?,
    ) {
        if (tmdbId == null) return
        scope.launch {
            try {
                entry(context).watchLater().add(tmdbId, type, title)
            } catch (ex: Exception) {
                Timber.w(ex, "Auto watch later failed")
            }
        }
    }

    fun toggleHidden(
        context: Context,
        tmdbId: Int?,
        jellyfinId: UUID?,
        title: String?,
    ) {
        val hidden = LabHidden.isHidden(tmdbId, jellyfinId)
        if (hidden) LabHidden.unhide(tmdbId, jellyfinId) else LabHidden.hide(tmdbId, jellyfinId)
        scope.launch {
            toast(
                context,
                if (hidden) {
                    "${title ?: "Title"} will show in suggestions again"
                } else {
                    "Hidden: ${title ?: "title"} now only shows when you search for it"
                },
            )
        }
    }

    /** Request with Seerr's default server/profile (all seasons for series). */
    fun request(
        context: Context,
        item: DiscoverItem,
    ) {
        scope.launch {
            try {
                val seerr = entry(context).seerrService()
                val post =
                    if (item.type == SeerrItemType.TV) {
                        val seasons =
                            seerr.api.tvApi
                                .tvTvIdGet(tvId = item.id)
                                .seasons
                                .orEmpty()
                                .mapNotNull { it.seasonNumber }
                                .filter { it > 0 }
                        RequestPostRequest(mediaType = RequestPostRequest.MediaType.TV, mediaId = item.id, seasons = seasons)
                    } else {
                        RequestPostRequest(mediaType = RequestPostRequest.MediaType.MOVIE, mediaId = item.id)
                    }
                seerr.api.requestApi.requestPost(post)
                entry(context).watchLater().add(item.id, item.type, item.title)
                toast(context, "Requested and added to Watch later: ${item.title ?: ""}")
            } catch (ex: Exception) {
                Timber.w(ex, "Request failed")
                toast(context, "Request failed: ${ex.localizedMessage ?: "error"}")
            }
        }
    }

    /** Films only, see [LabCancelRequestDialog] for series */
    fun cancelRequest(
        context: Context,
        item: DiscoverItem,
    ) {
        scope.launch {
            try {
                val seerr = entry(context).seerrService()
                val requests: List<MediaRequest> =
                    seerr.api.moviesApi
                        .movieMovieIdGet(movieId = item.id)
                        .mediaInfo
                        ?.requests
                        .orEmpty()
                if (requests.isEmpty()) {
                    toast(context, "No request to cancel")
                    return@launch
                }
                requests.forEach { seerr.api.requestApi.requestRequestIdDelete(it.id.toString()) }
                toast(context, "Request cancelled: ${item.title ?: ""}")
            } catch (ex: Exception) {
                Timber.w(ex, "Cancel request failed")
                toast(context, "Couldn't cancel. In Seerr, give the TV user the \"Manage Requests\" permission.")
            }
        }
    }
}

/** Long-press menu for a suggestion (Seerr) card. */
@Composable
fun LabDiscoverMenu(
    item: DiscoverItem,
    onDismissRequest: () -> Unit,
    onRequestSeasons: () -> Unit = {},
    onCancelSeasons: () -> Unit = {},
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { LabActions.loadWatchLater(context) }
    val inWatchLater = remember(item) { LabActions.isInWatchLater(context, item.id) }
    val hidden = remember(item) { LabHidden.isHidden(item) }
    val requested =
        item.availability in setOf(SeerrAvailability.PENDING, SeerrAvailability.PROCESSING, SeerrAvailability.PARTIALLY_AVAILABLE)
    val available = item.availability == SeerrAvailability.AVAILABLE
    val items =
        buildList {
            add(
                DialogItem(if (inWatchLater) "Remove from Watch later" else "Add to Watch later", R.string.fa_clock, dismissOnClick = true) {
                    LabActions.toggleWatchLater(context, item.id, item.type, item.title)
                },
            )
            if (!available && !requested) {
                add(DialogItem("Request", R.string.fa_cloud_arrow_down, dismissOnClick = true) { LabActions.request(context, item) })
            }
            if (requested && item.type == SeerrItemType.TV) {
                add(DialogItem(R.string.lab_request_seasons, R.string.fa_cloud_arrow_down, dismissOnClick = true, onClick = onRequestSeasons))
            }
            if (requested) {
                add(
                    DialogItem("Cancel request", R.string.fa_circle_xmark, dismissOnClick = true) {
                        // A series can have a request for each season: ask which one
                        if (item.type == SeerrItemType.TV) onCancelSeasons() else LabActions.cancelRequest(context, item)
                    },
                )
            }
            add(
                DialogItem(if (hidden) "Show in suggestions again" else "Hide from suggestions", R.string.fa_eye_slash, dismissOnClick = true) {
                    LabActions.toggleHidden(context, item.id, item.jellyfinItemId, item.title)
                },
            )
        }
    DialogPopup(
        showDialog = true,
        title = item.title ?: "",
        dialogItems = items,
        onDismissRequest = onDismissRequest,
        dismissOnClick = true,
    )
}

/** Holds the long-press menu for suggestion cards: call show(item), render Menu(). */
class LabDiscoverMenuState {
    var item by mutableStateOf<DiscoverItem?>(null)
    internal var requestSeasons by mutableStateOf<DiscoverItem?>(null)
    internal var cancelSeasons by mutableStateOf<DiscoverItem?>(null)
}

@Composable
fun rememberLabDiscoverMenu(): LabDiscoverMenuState {
    val state = remember { LabDiscoverMenuState() }
    state.item?.let { item ->
        LabDiscoverMenu(
            item = item,
            onDismissRequest = { state.item = null },
            onRequestSeasons = { state.requestSeasons = item },
            onCancelSeasons = { state.cancelSeasons = item },
        )
    }
    state.requestSeasons?.let { LabRequestSeasonsDialog(it.id, it.title ?: "") { state.requestSeasons = null } }
    state.cancelSeasons?.let { LabCancelRequestDialog(it.id) { state.cancelSeasons = null } }
    return state
}

object LabActionsHelper {
    fun com.github.damontecres.wholphin.data.model.BaseItem.tmdb(): Int? = labTmdbId()
}
