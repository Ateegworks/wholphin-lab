package com.github.damontecres.wholphin.ui.lab

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.MediaRequest
import com.github.damontecres.wholphin.api.seerr.model.RequestPostRequest
import com.github.damontecres.wholphin.api.seerr.model.RequestRequestIdPutRequest
import com.github.damontecres.wholphin.api.seerr.model.TvDetails
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.SeerrServerRepository
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.detail.discover.RequestSeason
import com.github.damontecres.wholphin.ui.detail.discover.RequestSeasonsDialog
import com.github.damontecres.wholphin.ui.detail.discover.SeerrRequestData
import com.github.damontecres.wholphin.ui.detail.discover.TvRequest
import com.github.damontecres.wholphin.ui.formatSeasonNumber
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.LoadingState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import timber.log.Timber
import javax.inject.Inject

/** Not in the library and not requested yet */
val RequestSeason.canDownload: Boolean
    get() = editable && (availability == SeerrAvailability.UNKNOWN || availability == SeerrAvailability.DELETED)

/** Requests that are still waiting or downloading */
fun List<MediaRequest>?.activeRequests(): List<MediaRequest> =
    orEmpty().filter { RequestStatus.from(it.status) !in setOf(RequestStatus.DECLINED, RequestStatus.COMPLETED) }

/** What Seerr knows about each season: in the library, requested, or free to request. */
fun labRequestSeasons(
    tv: TvDetails,
    is4k: Boolean,
    currentUserId: Int?,
): List<RequestSeason> {
    val requests = tv.mediaInfo?.requests.orEmpty().filter { (it.is4k == true) == is4k }
    return tv.seasons.orEmpty().mapNotNull { season ->
        val number = season.seasonNumber ?: return@mapNotNull null
        val seasonRequests =
            requests.mapNotNull { request ->
                request.seasons
                    ?.firstOrNull { it.seasonNumber == number }
                    // Not status4k because the request itself is marked as is4k or not
                    ?.let { request to RequestStatus.from(it.status) }
            }
        // A request in progress matters more than an older one that is finished
        val active = seasonRequests.firstOrNull { it.second == RequestStatus.APPROVED } ?: seasonRequests.firstOrNull { it.second == RequestStatus.PENDING }
        val status = active?.second ?: seasonRequests.maxOfOrNull { it.second } ?: RequestStatus.UNKNOWN
        val known =
            (listOf(season) + tv.mediaInfo?.seasons.orEmpty().filter { it.seasonNumber == number })
                .mapNotNull { SeerrAvailability.from(if (is4k) it.status4k else it.status) }
                .maxOrNull() ?: SeerrAvailability.UNKNOWN
        val availability =
            when (status) {
                RequestStatus.PENDING -> SeerrAvailability.PENDING
                // Its episodes may have arrived already
                RequestStatus.APPROVED ->
                    known.takeIf { it == SeerrAvailability.AVAILABLE || it == SeerrAvailability.PARTIALLY_AVAILABLE } ?: SeerrAvailability.PROCESSING
                RequestStatus.DECLINED, RequestStatus.FAILURE, RequestStatus.UNKNOWN, RequestStatus.COMPLETED -> known
            }
        RequestSeason(
            season = season,
            status = status,
            availability = availability,
            editable =
                when (status) {
                    RequestStatus.PENDING -> {
                        seasonRequests.any { (request, requestStatus) ->
                            requestStatus == RequestStatus.PENDING &&
                                request.status == RequestStatus.PENDING.status &&
                                currentUserId != null &&
                                request.requestedBy?.id == currentUserId
                        }
                    }

                    // Seerr refuses a second request until this one is cancelled
                    RequestStatus.APPROVED, RequestStatus.FAILURE -> {
                        false
                    }

                    RequestStatus.DECLINED, RequestStatus.UNKNOWN, RequestStatus.COMPLETED -> {
                        known == SeerrAvailability.UNKNOWN || known == SeerrAvailability.DELETED || known == SeerrAvailability.PENDING
                    }
                },
        )
    }
}

private fun TvDetails.ownPendingRequest(
    is4k: Boolean,
    currentUserId: Int?,
): MediaRequest? =
    mediaInfo?.requests?.firstOrNull {
        it.status == RequestStatus.PENDING.status &&
            (it.is4k == true) == is4k &&
            currentUserId != null &&
            it.requestedBy?.id == currentUserId
    }

/** Sends the request, or changes the user's request that still waits for approval. */
suspend fun SeerrService.labSubmitTvRequest(
    tv: TvDetails,
    request: TvRequest,
    currentUserId: Int?,
) {
    val pending = tv.ownPendingRequest(request.is4k, currentUserId)
    val serverId =
        when {
            request.profileId == null && request.folder == null -> null
            request.is4k -> request.data.server4kId
            else -> request.data.serverId
        }
    if (pending != null) {
        Timber.v("User has pending request, will update")
        api.requestApi.requestRequestIdPut(
            requestId = pending.id.toString(),
            requestRequestIdPutRequest =
                RequestRequestIdPutRequest(
                    is4k = request.is4k,
                    mediaType = RequestRequestIdPutRequest.MediaType.TV,
                    seasons = request.seasons,
                    serverId = serverId,
                    profileId = request.profileId,
                    rootFolder = request.folder,
                ),
        )
    } else {
        Timber.v("New request for %s seasons", request.seasons.size)
        api.requestApi.requestPost(
            RequestPostRequest(
                is4k = request.is4k,
                mediaId = request.tvId,
                mediaType = RequestPostRequest.MediaType.TV,
                seasons = request.seasons,
                serverId = serverId,
                profileId = request.profileId,
                rootFolder = request.folder,
                tags = emptyList(),
            ),
        )
    }
}

data class LabSeasonRequestState(
    val tv: TvDetails? = null,
    val error: Throwable? = null,
    val seasons: List<RequestSeason> = emptyList(),
    val seasons4k: List<RequestSeason> = emptyList(),
    val requestEnabled: Boolean = false,
    val request4kEnabled: Boolean = false,
    val requestData: SeerrRequestData? = null,
) {
    /** Seasons to offer beside the ones in the library, requested ones included. No specials. */
    fun missing(inLibrary: Set<Int>): List<RequestSeason> =
        if (!requestEnabled) {
            emptyList()
        } else {
            seasons.filter {
                val number = it.season.seasonNumber ?: 0
                number > 0 &&
                    number !in inLibrary &&
                    it.season.episodeCount != 0 &&
                    (it.canDownload || it.availability == SeerrAvailability.PENDING || it.availability == SeerrAvailability.PROCESSING)
            }
        }
}

/** Requests for single seasons of a series, from its library page or a long press on its card. */
@HiltViewModel
class LabSeasonRequestViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val seerrService: SeerrService,
        private val seerrServerRepository: SeerrServerRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(LabSeasonRequestState())
        val state: StateFlow<LabSeasonRequestState> = _state
        private var loadJob: Job? = null
        private var submitJob: Job? = null

        /** Stays quiet when Seerr is off or the PC is asleep: the page then shows only the library. */
        fun load(tmdbId: Int) {
            loadJob?.cancel()
            loadJob =
                viewModelScope.launchIO {
                    seerrService.active.collectLatest { active -> if (active) fetch(tmdbId) }
                }
        }

        private suspend fun fetch(tmdbId: Int) {
            try {
                val tv = seerrService.api.tvApi.tvTvIdGet(tvId = tmdbId)
                val current = seerrServerRepository.current.first()
                val userId = current?.config?.id
                _state.update {
                    it.copy(
                        tv = tv,
                        error = null,
                        seasons = labRequestSeasons(tv, false, userId),
                        seasons4k = labRequestSeasons(tv, true, userId),
                        requestEnabled = current?.requestTvEnabled ?: false,
                        request4kEnabled = current?.request4kTvEnabled ?: false,
                    )
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Season requests failed for %s", tmdbId)
                _state.update { it.copy(error = ex) }
            }
        }

        fun loadRequestData() {
            viewModelScope.launchIO {
                val data =
                    try {
                        seerrService.getProfilesAndFolders(SeerrItemType.TV)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Error getting profiles & folders")
                        SeerrRequestData()
                    }
                _state.update { it.copy(requestData = data) }
            }
        }

        /** One season with Seerr's default server and quality */
        fun requestSeason(number: Int) {
            val tv = state.value.tv ?: return
            submit { userId ->
                // Changing a waiting request replaces its seasons, so keep them
                val waiting =
                    tv
                        .ownPendingRequest(false, userId)
                        ?.seasons
                        ?.mapNotNull { it.seasonNumber }
                        .orEmpty()
                TvRequest(
                    data = SeerrRequestData(),
                    tvId = tv.id!!,
                    seasons = (waiting + number).distinct().sorted(),
                    is4k = false,
                    profileId = null,
                    folder = null,
                )
            }
        }

        fun request(request: TvRequest) = submit { request }

        private fun submit(build: (Int?) -> TvRequest) {
            val tv = state.value.tv ?: return
            // A second press while the first is being sent
            if (submitJob?.isActive == true) return
            submitJob =
                viewModelScope.launchIO {
                    val userId = seerrServerRepository.currentUserId.first()
                    val request = build(userId)
                    try {
                        seerrService.labSubmitTvRequest(tv, request, userId)
                        LabActions.addToWatchLater(context, request.tvId, SeerrItemType.TV, tv.name)
                        showToast(context, context.getString(R.string.lab_requested, tv.name ?: ""))
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Season request failed")
                        showToast(context, context.getString(R.string.lab_request_failed, ex.localizedMessage ?: ""))
                    }
                    fetch(request.tvId)
                }
        }

        fun cancel(requestId: Int) {
            val tmdbId = state.value.tv?.id ?: return
            viewModelScope.launchIO {
                try {
                    seerrService.api.requestApi.requestRequestIdDelete(requestId.toString())
                    showToast(context, context.getString(R.string.lab_cancel_request_done))
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Cancel request failed")
                    showToast(context, context.getString(R.string.lab_cancel_request_failed))
                }
                fetch(tmdbId)
            }
        }
    }

/** Shared by everything on the page that is about the same series; refreshes when the page comes back. */
@Composable
fun labSeasonRequestViewModel(tmdbId: Int): LabSeasonRequestViewModel {
    val viewModel: LabSeasonRequestViewModel = hiltViewModel(key = "lab_seasons_$tmdbId")
    LifecycleResumeEffect(tmdbId) {
        viewModel.load(tmdbId)
        onPauseOrDispose {}
    }
    return viewModel
}

/** The season list with switches, for a series that is already requested or partly in the library. */
@Composable
fun LabRequestSeasonsDialog(
    tmdbId: Int,
    title: String,
    onDismissRequest: () -> Unit,
) {
    val viewModel = labSeasonRequestViewModel(tmdbId)
    val state by viewModel.state.collectAsState()
    LaunchedEffect(tmdbId) { viewModel.loadRequestData() }
    val data = state.requestData
    val error = state.error
    RequestSeasonsDialog(
        id = tmdbId,
        title = title,
        loading =
            when {
                state.tv != null && data != null -> LoadingState.Success
                state.tv == null && error != null -> LoadingState.Error(error)
                else -> LoadingState.Loading
            },
        data = data ?: SeerrRequestData(),
        seasons = state.seasons,
        seasons4k = state.seasons4k,
        requestEnabled = state.requestEnabled,
        request4kEnabled = state.request4kEnabled,
        onSubmit = {
            viewModel.request(it)
            onDismissRequest()
        },
        onDismissRequest = onDismissRequest,
    )
}

/** Loads the series' requests, then asks which one to cancel. */
@Composable
fun LabCancelRequestDialog(
    tmdbId: Int,
    onDismissRequest: () -> Unit,
) {
    val viewModel = labSeasonRequestViewModel(tmdbId)
    val state by viewModel.state.collectAsState()
    val tv = state.tv
    if (tv == null && state.error == null) return
    LabCancelRequestMenu(
        requests = tv?.mediaInfo?.requests.activeRequests(),
        onCancel = viewModel::cancel,
        onDismissRequest = onDismissRequest,
    )
}

@Composable
fun LabCancelRequestMenu(
    requests: List<MediaRequest>,
    onCancel: (Int) -> Unit,
    onDismissRequest: () -> Unit,
) = DialogPopup(
    showDialog = true,
    title = stringResource(R.string.lab_cancel_request_title),
    dialogItems = labCancelRequestItems(requests, onCancel),
    onDismissRequest = onDismissRequest,
    dismissOnClick = true,
    waitToLoad = false,
)

fun labCancelRequestItems(
    requests: List<MediaRequest>,
    onCancel: (Int) -> Unit,
): List<DialogItem> =
    if (requests.isEmpty()) {
        listOf(DialogItem(R.string.lab_cancel_request_none, R.string.fa_circle_xmark, dismissOnClick = true) {})
    } else {
        requests.map { request ->
            DialogItem(
                headlineContent = {
                    Text(
                        text =
                            request.seasons
                                .orEmpty()
                                .mapNotNull { it.seasonNumber }
                                .sorted()
                                .joinToString(", ") { formatSeasonNumber(it) }
                                .ifEmpty { stringResource(R.string.request) },
                    )
                },
                onClick = { onCancel(request.id) },
                dismissOnClick = true,
            )
        }
    }
