package com.github.damontecres.wholphin.ui.lab

import com.github.damontecres.wholphin.data.filter.labDefaultFromYear
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.discover.DiscoverRowData
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.DiscoverRequestType
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.LabRatingFilter
import com.github.damontecres.wholphin.util.LabSafety
import com.github.damontecres.wholphin.services.labVisible
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.filter.DiscoverSort
import com.github.damontecres.wholphin.data.filter.DiscoverSortAndDirection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.api.client.extensions.itemsApi
import timber.log.Timber
import javax.inject.Inject

/** A home row from Seerr plus where "View more" goes (null = no View more). */
data class LabHomeRow(
    val row: DiscoverRowData,
    val more: Destination? = null,
    /** Stable name of the row, so focus can come back to it */
    val key: String,
    /** Top rated rows show 1, 2, 3... next to each title */
    val ranked: Boolean = false,
)

data class LabHomeDiscoverState(
    val watchLater: LabHomeRow? = null,
    val forYou: LabHomeRow? = null,
    val discoverRows: List<LabHomeRow> = emptyList(),
    /** Titles offered one at a time at the top of home */
    val picks: List<LabHeroPick> = emptyList(),
) {
    val rows: List<LabHomeRow> get() = listOfNotNull(watchLater, forYou) + discoverRows
}

/**
 * Wholphin Lab: rows on the home page from Seerr, after the library rows:
 * Watch later, "For you" (recommendations from what is in your library),
 * Trending, Top rated movies/series/anime, Popular movies/series.
 * Known titles only, rated 6+ (when that setting is on), no explicit titles,
 * and a title appears in only one of these rows.
 */
@HiltViewModel
class LabHomeDiscoverViewModel
    @Inject
    constructor(
        private val seerrService: SeerrService,
        private val watchLaterService: LabWatchLaterService,
        private val api: org.jellyfin.sdk.api.client.ApiClient,
        private val serverRepository: com.github.damontecres.wholphin.data.ServerRepository,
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
                LabSafety.ensureKeywords(seerrService.api.searchApi)
                viewModelScope.launchIO {
                    // Watch later row: reload whenever the list changes
                    watchLaterService.version.collect {
                        val row =
                            try {
                                watchLaterService.items().labVisibleIgnoringHidden().takeIf { it.isNotEmpty() }?.let { items ->
                                    LabHomeRow(DiscoverRowData(StringStringProvider("Watch later"), DataLoadingState.Success(items), DiscoverRequestType.UNKNOWN), key = "watch_later")
                                }
                            } catch (ex: Exception) {
                                Timber.w(ex, "Lab watch later row failed")
                                null
                            }
                        state.update { it.copy(watchLater = row) }
                    }
                }
                val seen = mutableSetOf<Pair<SeerrItemType, Int>>()

                fun unique(
                    items: List<DiscoverItem>,
                    minVotes: Int = LAB_MIN_VOTES,
                ): List<DiscoverItem> = items.labVisible().filter { passesRating(it, minVotes) }.filter { seen.add(it.type to it.id) }

                // "For you": recommendations from the titles most recently added to the library
                val recommendations =
                    try {
                        recommendationsFromLibrary()
                    } catch (ex: Exception) {
                        Timber.w(ex, "Lab recommendations failed")
                        emptyList()
                    }
                val reasons = recommendations.associate { (item, because) -> (item.type to item.id) to because }
                val forYou =
                    try {
                        unique(recommendations.map { it.first })
                            .takeIf { it.size >= 4 }
                            ?.let { LabHomeRow(DiscoverRowData(StringStringProvider("For you"), DataLoadingState.Success(it), DiscoverRequestType.UNKNOWN), key = "for_you") }
                    } catch (ex: Exception) {
                        Timber.w(ex, "Lab for-you row failed")
                        null
                    }
                val picks =
                    (forYou?.row?.items as? DataLoadingState.Success<List<DiscoverItem>>)
                        ?.data
                        .orEmpty()
                        .filter { it.backDropUrl != null }
                        .take(8)
                        .map { LabHeroPick(reason = "Because you have ${reasons[it.type to it.id]}", suggestion = it) }
                state.update { it.copy(forYou = forYou, picks = picks) }

                val topMovies = DiscoverFilter(sortBy = DiscoverSortAndDirection(DiscoverSort.TMDB_VOTE), voteCountGte = 2000)
                val topSeries = DiscoverFilter(sortBy = DiscoverSortAndDirection(DiscoverSort.TMDB_VOTE), voteCountGte = 500)
                val topAnime = DiscoverFilter(sortBy = DiscoverSortAndDirection(DiscoverSort.TMDB_VOTE), voteCountGte = 300, genreIds = listOf(16), language = "ja")
                fun movieRow(title: String, f: DiscoverFilter) =
                    Triple(title, suspend { movies(f) }, Destination.DiscoverMoreResult(DiscoverRequestType.DISCOVER_MOVIES, 0, f, StringStringProvider(title)))

                fun tvRow(title: String, f: DiscoverFilter) =
                    Triple(title, suspend { tv(f) }, Destination.DiscoverMoreResult(DiscoverRequestType.DISCOVER_TV, 0, f, StringStringProvider(title)))

                fun g(vararg ids: Int) = DiscoverFilter(genreIds = ids.toList())
                val sources =
                    listOf(
                        Triple("Trending this week", suspend { seerrService.trending() }, Destination.DiscoverMoreResult(type = DiscoverRequestType.TRENDING)),
                        movieRow("Top rated movies", topMovies),
                        tvRow("Top rated series", topSeries),
                        tvRow("Top rated anime", topAnime),
                        Triple("Popular movies", suspend { seerrService.discoverMovies() }, Destination.DiscoverMoreResult(type = DiscoverRequestType.DISCOVER_MOVIES)),
                        Triple("Popular series", suspend { seerrService.discoverTv() }, Destination.DiscoverMoreResult(type = DiscoverRequestType.DISCOVER_TV)),
                        tvRow("Popular anime", DiscoverFilter(genreIds = listOf(16), language = "ja")),
                        movieRow("On Apple TV+ and OSN+", DiscoverFilter(networkIds = listOf(350, 629))),
                        movieRow("Action movies", g(28)),
                        tvRow("Crime series", g(80)),
                        movieRow("Thrillers", g(53)),
                        tvRow("Drama series", g(18)),
                        movieRow("Sci-fi movies", g(878)),
                        tvRow("Sci-fi & fantasy series", g(10765)),
                        movieRow("Comedy movies", g(35)),
                        movieRow("Arab cinema", DiscoverFilter(language = "ar", voteCountGte = LAB_MIN_VOTES_ARABIC)),
                        movieRow("Horror movies", g(27)),
                        tvRow("Comedy series", g(35)),
                        movieRow("Crime movies", g(80)),
                        tvRow("Mystery series", g(9648)),
                        movieRow("Mystery movies", g(9648)),
                        tvRow("Action & adventure series", g(10759)),
                        movieRow("Drama movies", g(18)),
                        movieRow("Adventure movies", g(12)),
                        movieRow("Anime movies", DiscoverFilter(genreIds = listOf(16), language = "ja")),
                        movieRow("War & history", DiscoverFilter(genreIds = listOf(10752, 36))),
                        movieRow("Family movies", g(10751)),
                        tvRow("Korean series", DiscoverFilter(language = "ko")),
                        movieRow("Documentaries", g(99)),
                        tvRow("Documentary series", g(99)),
                    )
                // Fetch in parallel, then de-duplicate in row order so the first row keeps a title
                val fetched =
                    kotlinx.coroutines.coroutineScope {
                        sources
                            .map { (title, fetch, _) ->
                                async {
                                    try {
                                        fetch()
                                    } catch (ex: Exception) {
                                        Timber.w(ex, "Lab discover row failed: %s", title)
                                        emptyList()
                                    }
                                }
                            }.awaitAll()
                    }
                val rows =
                    sources.zip(fetched).mapNotNull { (src, list) ->
                        val items = unique(list, if (src.first == "Arab cinema") LAB_MIN_VOTES_ARABIC else LAB_MIN_VOTES)
                        if (items.size < 4) null else LabHomeRow(DiscoverRowData(StringStringProvider(src.first), DataLoadingState.Success(items), DiscoverRequestType.UNKNOWN), src.third, key = src.first, ranked = src.first.startsWith("Top rated"))
                    }
                state.update { it.copy(discoverRows = rows) }
            }
        }

        private suspend fun movies(filter: DiscoverFilter): List<DiscoverItem> =
            filter.discoverMovies(seerrService.api.searchApi, 1).results.orEmpty().map { seerrService.createDiscoverItem(it) }

        private suspend fun tv(filter: DiscoverFilter): List<DiscoverItem> =
            filter.discoverTv(seerrService.api.searchApi, 1).results.orEmpty().map { seerrService.createDiscoverItem(it) }

        /**
         * TMDB recommendations for up to 8 movies/series most recently added to
         * the library, ranked by how many of them recommend the same title.
         * Titles already in the library are left out. Each comes with the name of the
         * library title that led to it.
         */
        private suspend fun recommendationsFromLibrary(): List<Pair<DiscoverItem, String>> {
            val userId = serverRepository.currentUser?.id ?: return emptyList()
            val recent =
                api.itemsApi
                    .getItems(
                        org.jellyfin.sdk.model.api.request.GetItemsRequest(
                            userId = userId,
                            recursive = true,
                            includeItemTypes = listOf(org.jellyfin.sdk.model.api.BaseItemKind.MOVIE, org.jellyfin.sdk.model.api.BaseItemKind.SERIES),
                            sortBy = listOf(org.jellyfin.sdk.model.api.ItemSortBy.DATE_CREATED),
                            sortOrder = listOf(org.jellyfin.sdk.model.api.SortOrder.DESCENDING),
                            fields = listOf(org.jellyfin.sdk.model.api.ItemFields.PROVIDER_IDS),
                            limit = 8,
                            enableTotalRecordCount = false,
                        ),
                    ).content.items
            val score = linkedMapOf<Pair<SeerrItemType, Int>, Scored>()
            recent.forEach { dto ->
                val tmdb = dto.providerIds?.entries?.firstOrNull { it.key.equals("Tmdb", true) }?.value?.toIntOrNull() ?: return@forEach
                val recs =
                    try {
                        if (dto.type == org.jellyfin.sdk.model.api.BaseItemKind.SERIES) {
                            seerrService.api.tvApi.tvTvIdRecommendationsGet(tvId = tmdb).results.orEmpty().map { seerrService.createDiscoverItem(it) }
                        } else {
                            seerrService.api.moviesApi.movieMovieIdRecommendationsGet(movieId = tmdb).results.orEmpty().map { seerrService.createDiscoverItem(it) }
                        }
                    } catch (ex: Exception) {
                        Timber.v(ex, "Lab for-you: recommendations failed for %s", tmdb)
                        emptyList()
                    }
                recs.take(10).forEachIndexed { i, rec ->
                    if (rec.availability == com.github.damontecres.wholphin.data.model.SeerrAvailability.AVAILABLE) return@forEachIndexed
                    val key = rec.type to rec.id
                    val prev = score[key]
                    score[key] = Scored(rec, (prev?.score ?: 0) + (10 - i), prev?.because ?: dto.name.orEmpty())
                }
            }
            return score.values.sortedByDescending { it.score }.map { it.item to it.because }.take(25)
        }

        private data class Scored(
            val item: DiscoverItem,
            val score: Int,
            val because: String,
        )

        private fun passesRating(
            item: DiscoverItem,
            minVotes: Int,
        ): Boolean {
            // Known titles only: TMDB vote count is roughly a tenth of IMDb's, so 150 TMDB votes ~ 1,000+ IMDb votes.
            if ((item.voteCount ?: 0) < minVotes) return false
            // Before 1990 hidden on home (search still finds them)
            item.releaseDate?.let { if (it.year < (labDefaultFromYear() ?: 0)) return false }
            if (!LabRatingFilter.enabled) return true
            val rating = item.voteAverage ?: return false
            return rating >= 6.0
        }

        fun open(item: DiscoverItem) = navigationManager.navigateTo(item.destination)

        fun more(destination: Destination) = navigationManager.navigateTo(destination)
    }

/** Explicit titles out, hidden ones kept (Watch later shows what you saved). */
private fun List<DiscoverItem>.labVisibleIgnoringHidden(): List<DiscoverItem> = filterNot { LabSafety.isBlocked(it) }

const val LAB_MIN_VOTES = 150

/** Arab films have far fewer TMDB votes; the usual limit would leave the row empty. */
const val LAB_MIN_VOTES_ARABIC = 20
