package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.discover.DiscoverRow
import com.github.damontecres.wholphin.ui.discover.DiscoverRowData
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.DiscoverRequestType
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.LabRatingFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import timber.log.Timber
import javax.inject.Inject

data class LabHomeDiscoverState(
    val watchLater: DiscoverRowData? = null,
    val discoverRows: List<DiscoverRowData> = emptyList(),
) {
    val rows: List<DiscoverRowData> get() = listOfNotNull(watchLater) + discoverRows
}

/**
 * Wholphin Lab: discovery rows on the home page (from Seerr): trending,
 * popular movies and popular series, after the library rows. Titles rated
 * under 6 are dropped, like the rest of the browse rows.
 */
@HiltViewModel
class LabHomeDiscoverViewModel
    @Inject
    constructor(
        private val seerrService: SeerrService,
        private val watchLaterService: LabWatchLaterService,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        val state = MutableStateFlow(LabHomeDiscoverState())

        init {
            viewModelScope.launchIO {
                // Seerr connects in the background after sign-in: wait until it is
                // connected instead of checking once (it is usually false at start)
                try {
                    seerrService.active.first { it }
                } catch (ex: Exception) {
                    Timber.w(ex, "Lab discover: Seerr not available")
                    return@launchIO
                }
                viewModelScope.launchIO {
                    // Watch later row: reload whenever the list changes
                    watchLaterService.version.collect {
                        val row =
                            try {
                                watchLaterService.items().takeIf { it.isNotEmpty() }?.let { items ->
                                    DiscoverRowData(StringStringProvider("Watch later"), DataLoadingState.Success(items), DiscoverRequestType.UNKNOWN)
                                }
                            } catch (ex: Exception) {
                                Timber.w(ex, "Lab watch later row failed")
                                null
                            }
                        state.update { it.copy(watchLater = row) }
                    }
                }
                val sources =
                    listOf(
                        Triple("Trending this week", DiscoverRequestType.TRENDING, suspend { seerrService.trending() }),
                        Triple("Popular movies", DiscoverRequestType.DISCOVER_MOVIES, suspend { seerrService.discoverMovies() }),
                        Triple("Popular series", DiscoverRequestType.DISCOVER_TV, suspend { seerrService.discoverTv() }),
                    )
                val rows =
                    sources.mapNotNull { (title, type, fetch) ->
                        try {
                            val items = fetch().filter(::passesRating)
                            if (items.isEmpty()) null else DiscoverRowData(StringStringProvider(title), DataLoadingState.Success(items), type)
                        } catch (ex: Exception) {
                            Timber.w(ex, "Lab discover row failed: %s", title)
                            null
                        }
                    }
                state.update { it.copy(discoverRows = rows) }
            }
        }

        private fun passesRating(item: DiscoverItem): Boolean {
            // Known titles only: TMDB vote count is roughly a tenth of IMDb's, so 150 TMDB votes ~ 1,000+ IMDb votes.
            if ((item.voteCount ?: 0) < LAB_MIN_VOTES) return false
            if (!LabRatingFilter.enabled) return true
            val rating = item.voteAverage ?: return false
            return rating >= 6.0
        }

        fun open(item: DiscoverItem) = navigationManager.navigateTo(item.destination)

        fun more(type: DiscoverRequestType) = navigationManager.navigateTo(Destination.DiscoverMoreResult(type = type))
    }

fun LazyListScope.labDiscoverRows(
    state: LabHomeDiscoverState,
    viewModel: LabHomeDiscoverViewModel,
) {
    state.rows.forEachIndexed { index, row ->
        item(key = "lab_discover_$index") {
            val focusRequester = remember { FocusRequester() }
            val hiddenKeys by com.github.damontecres.wholphin.util.LabHidden.keys.collectAsState()
            val shownRow =
                remember(row, hiddenKeys) {
                    val items = (row.items as? DataLoadingState.Success<List<DiscoverItem>>)?.data
                    if (items == null) row else row.copy(items = DataLoadingState.Success(items.filterNot { com.github.damontecres.wholphin.util.LabHidden.isHidden(it) }))
                }
            DiscoverRow(
                row = shownRow,
                onClickItem = { _, item -> viewModel.open(item) },
                onLongClickItem = { _, _ -> },
                onCardFocus = {},
                focusRequester = focusRequester,
                enableViewMore = row.type != DiscoverRequestType.UNKNOWN,
                onClickViewMore = { viewModel.more(row.type) },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
            )
        }
    }
}

const val LAB_MIN_VOTES = 150
