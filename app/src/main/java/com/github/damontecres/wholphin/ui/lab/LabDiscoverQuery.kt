package com.github.damontecres.wholphin.ui.lab

import com.github.damontecres.wholphin.data.filter.labDefaultFromYear
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.filter.DiscoverSort
import com.github.damontecres.wholphin.data.filter.DiscoverSortAndDirection
import com.github.damontecres.wholphin.data.filter.LAB_DEFAULT_FROM_YEAR
import com.github.damontecres.wholphin.api.seerr.model.MovieResult
import com.github.damontecres.wholphin.api.seerr.model.TvResult
import com.github.damontecres.wholphin.services.SeerrApi
import com.github.damontecres.wholphin.util.DiscoverRequestHandler
import com.github.damontecres.wholphin.util.QueryResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** What Discover shows. The last three are ready-made lists that Seerr can't filter further. */
enum class LabShow(
    val label: String,
    val filterable: Boolean = true,
) {
    EVERYTHING("Everything"),
    FILMS("Films"),
    SERIES("Series"),
    ANIME("Anime"),
    TRENDING("Trending now", false),
    UPCOMING_FILMS("Upcoming films", false),
    UPCOMING_SERIES("Upcoming series", false),
}

/** One genre list for films and series; TMDB uses different ids for the two. */
enum class LabGenre(
    val label: String,
    val movieId: Int?,
    val tvId: Int?,
    vararg val libraryNames: String,
) {
    ACTION("Action", 28, 10759, "Action", "Action & Adventure"),
    ADVENTURE("Adventure", 12, 10759, "Adventure", "Action & Adventure"),
    ANIMATION("Animation", 16, 16, "Animation"),
    COMEDY("Comedy", 35, 35, "Comedy"),
    CRIME("Crime", 80, 80, "Crime"),
    DOCUMENTARY("Documentary", 99, 99, "Documentary"),
    DRAMA("Drama", 18, 18, "Drama"),
    FAMILY("Family", 10751, 10751, "Family"),
    FANTASY("Fantasy", 14, 10765, "Fantasy", "Sci-Fi & Fantasy"),
    HISTORY("History", 36, null, "History"),
    HORROR("Horror", 27, null, "Horror"),
    KIDS("Kids", null, 10762, "Kids", "Children"),
    MYSTERY("Mystery", 9648, 9648, "Mystery"),
    REALITY("Reality", null, 10764, "Reality"),
    ROMANCE("Romance", 10749, null, "Romance"),
    SCIFI("Sci-Fi", 878, 10765, "Science Fiction", "Sci-Fi", "Sci-Fi & Fantasy"),
    THRILLER("Thriller", 53, null, "Thriller"),
    WAR("War", 10752, 10768, "War", "War & Politics"),
    WESTERN("Western", 37, 37, "Western"),
}

/** Country choices. Seerr can only filter by original language, so each one is a language. */
enum class LabCountry(
    val label: String,
    val language: String,
    vararg val libraryNames: String,
) {
    ENGLISH("US, UK, Australia", "en", "United States", "United Kingdom", "Australia", "Canada", "USA", "UK"),
    ARAB(
        "Arab countries",
        "ar",
        "Egypt",
        "Saudi Arabia",
        "Lebanon",
        "Syria",
        "Jordan",
        "Morocco",
        "Tunisia",
        "Algeria",
        "Iraq",
        "Kuwait",
        "Palestin",
        "Emirates",
        "Qatar",
    ),
    KOREA("Korea", "ko", "Korea"),
    JAPAN("Japan", "ja", "Japan"),
    TURKEY("Turkey", "tr", "Turkey", "T\u00fcrkiye"),
    INDIA("India", "hi", "India"),
    CHINA("China", "zh", "China", "Taiwan"),
    FRANCE("France", "fr", "France"),
    SPAIN("Spain, Latin America", "es", "Spain", "Mexico", "Argentina", "Colombia", "Chile"),
    GERMANY("Germany", "de", "Germany"),
    ITALY("Italy", "it", "Italy"),
    IRAN("Iran", "fa", "Iran"),
    BRAZIL("Brazil, Portugal", "pt", "Brazil", "Portugal"),
    SWEDEN("Sweden", "sv", "Sweden"),
    DENMARK("Denmark", "da", "Denmark"),
    RUSSIA("Russia", "ru", "Russia"),
}

enum class LabLength(
    val label: String,
    val from: Duration?,
    val to: Duration?,
) {
    SHORT("Under 1 hour", null, 60.minutes),
    MEDIUM("1 to 2 hours", 60.minutes, 120.minutes),
    LONG("Over 2 hours", 120.minutes, null),
}

enum class LabSort(
    val label: String,
    val sort: DiscoverSort,
) {
    POPULAR("Popular first", DiscoverSort.POPULARITY),
    BEST("Best rated first", DiscoverSort.TMDB_VOTE),
    NEWEST("Newest first", DiscoverSort.RELEASE_DATE),
}

data class LabWhere(
    val id: Int,
    val name: String,
) {
    companion object {
        /** Not a streaming service: what is in the Jellyfin library */
        val Ready = LabWhere(-1, "Ready to watch")
        val AppleTv = LabWhere(350, "Apple TV+")
        val Osn = LabWhere(629, "OSN+")
    }
}

data class LabDiscoverQuery(
    val show: LabShow = LabShow.EVERYTHING,
    val genres: Set<LabGenre> = emptySet(),
    val minRating: Int? = null,
    val fromYear: Int? = labDefaultFromYear(),
    val country: LabCountry? = null,
    val length: LabLength? = null,
    val where: LabWhere? = null,
    val sort: LabSort = LabSort.POPULAR,
) {
    private fun baseFilter() =
        DiscoverFilter(
            language = if (show == LabShow.ANIME) "ja" else country?.language,
            voteAverageGte = minRating,
            voteCountGte =
                when {
                    // A few enthusiastic votes shouldn't top "best rated"
                    sort == LabSort.BEST && country == null -> 300
                    country == LabCountry.ARAB -> LAB_MIN_VOTES_ARABIC
                    else -> null
                },
            fromYear = fromYear,
            networkIds = where?.let { listOf(it.id) },
            withRuntimeGte = length?.from,
            withRuntimeLte = length?.to,
            sortBy = DiscoverSortAndDirection(sort.sort),
        )

    /** The request for one side, or null when nothing on that side can match. */
    private fun side(
        type: LabShow,
        genreId: (LabGenre) -> Int?,
    ): DiscoverFilter? {
        if (show != LabShow.EVERYTHING && show != LabShow.ANIME && show != type) return null
        val ids = genres.mapNotNull(genreId).distinct()
        if (genres.isNotEmpty() && ids.isEmpty()) return null
        val base = baseFilter()
        return when {
            show != LabShow.ANIME -> base.copy(genreIds = ids.ifEmpty { null })

            // Genres are "any of", so anime itself has to be asked for in another way
            ids.isEmpty() -> base.copy(genreIds = listOf(LabGenre.ANIMATION.movieId!!))

            else -> base.copy(genreIds = ids, keywordIds = listOf(KEYWORD_ANIME))
        }
    }

    val movieFilter: DiscoverFilter? get() = side(LabShow.FILMS, LabGenre::movieId)
    val tvFilter: DiscoverFilter? get() = side(LabShow.SERIES, LabGenre::tvId)

    /** The same choices for a title in the Jellyfin library ("Ready to watch"). */
    fun matchesLibrary(item: BaseItemDto): Boolean {
        val isAnime =
            item.genres.orEmpty().any { it.equals("Anime", true) } ||
                (item.hasGenre(LabGenre.ANIMATION) && item.productionLocations.orEmpty().any { it.contains("Japan", true) })
        val runtime = item.runTimeTicks?.ticks
        return when (show) {
            LabShow.FILMS -> item.type == BaseItemKind.MOVIE
            LabShow.SERIES -> item.type == BaseItemKind.SERIES
            LabShow.ANIME -> isAnime
            else -> true
        } &&
            (genres.isEmpty() || genres.any { item.hasGenre(it) }) &&
            (minRating == null || (item.communityRating ?: 0f) >= minRating) &&
            (fromYear == null || (item.productionYear ?: fromYear) >= fromYear) &&
            (
                country == null ||
                    item.productionLocations.orEmpty().any { place -> country.libraryNames.any { place.contains(it, true) } }
            ) &&
            (length?.from == null || (runtime != null && runtime >= length.from)) &&
            (length?.to == null || (runtime != null && runtime <= length.to))
    }

    private fun BaseItemDto.hasGenre(genre: LabGenre) = genres.orEmpty().any { name -> genre.libraryNames.any { it.equals(name, true) } }

    companion object {
        /** TMDB keyword "anime" */
        private const val KEYWORD_ANIME = 210024
    }
}

/** Films and series in one list: reads the same page of both and merges them in the chosen order. */
class LabMixedRequestHandler(
    private val query: LabDiscoverQuery,
) : DiscoverRequestHandler<Any> {
    override suspend fun execute(
        api: SeerrApi,
        pageNumber: Int,
    ): QueryResult<Any> =
        coroutineScope {
            val movies = async { query.movieFilter?.discoverMovies(api.api.searchApi, pageNumber) }
            val series = async { query.tvFilter?.discoverTv(api.api.searchApi, pageNumber) }
            val movieItems = movies.await()?.results.orEmpty()
            val seriesItems = series.await()?.results.orEmpty()
            QueryResult(
                merge(movieItems, seriesItems),
                (movies.await()?.totalResults ?: 0) + (series.await()?.totalResults ?: 0),
            )
        }

    private fun merge(
        movies: List<MovieResult>,
        series: List<TvResult>,
    ): List<Any> {
        // Popularity isn't comparable between films and series, so those take turns
        val turns =
            (0 until maxOf(movies.size, series.size)).flatMap { listOfNotNull(movies.getOrNull(it), series.getOrNull(it)) }
        return when (query.sort) {
            LabSort.POPULAR -> turns
            LabSort.BEST -> turns.sortedByDescending { it.voteAverage() }
            LabSort.NEWEST -> turns.sortedByDescending { it.date() }
        }
    }

    private fun Any.voteAverage(): Double =
        when (this) {
            is MovieResult -> (voteAverage as? Number)?.toDouble()
            is TvResult -> (voteAverage as? Number)?.toDouble()
            else -> null
        } ?: 0.0

    private fun Any.date(): String =
        when (this) {
            is MovieResult -> releaseDate
            is TvResult -> firstAirDate
            else -> null
        }.orEmpty()
}
