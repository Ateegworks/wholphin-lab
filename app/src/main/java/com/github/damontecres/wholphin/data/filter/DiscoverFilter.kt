package com.github.damontecres.wholphin.data.filter

import com.github.damontecres.wholphin.util.LabSettings
import androidx.annotation.StringRes
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.SearchApi
import com.github.damontecres.wholphin.api.seerr.SearchApi.CertificationModeDiscoverTvGet
import com.github.damontecres.wholphin.api.seerr.model.DiscoverMoviesGet200Response
import com.github.damontecres.wholphin.api.seerr.model.DiscoverTvGet200Response
import com.github.damontecres.wholphin.api.seerr.model.TvShowStatus
import com.github.damontecres.wholphin.ui.data.flip
import kotlinx.serialization.Serializable
import org.jellyfin.sdk.model.api.SortOrder
import java.time.format.DateTimeFormatter
import kotlin.time.Duration

private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-M-d")

enum class DiscoverSort(
    val key: String,
    @param:StringRes val stringRes: Int,
    val tvKey: String = key,
) {
    POPULARITY("popularity", R.string.popularity),
    RELEASE_DATE("release_date", R.string.sort_by_date_released, "first_air_date"),
    TMDB_VOTE("vote_average", R.string.community_rating),
    ALPHABETICAL("original_title", R.string.sort_by_name),
}

private val SortOrder.key get() =
    when (this) {
        SortOrder.ASCENDING -> "asc"
        SortOrder.DESCENDING -> "desc"
    }

@Serializable
data class DiscoverSortAndDirection(
    val sort: DiscoverSort = DiscoverSort.POPULARITY,
    val direction: SortOrder = SortOrder.DESCENDING,
) {
    fun key(isTv: Boolean) = if (isTv) "${sort.tvKey}.${direction.key}" else "${sort.key}.${direction.key}"

    fun flip() = copy(direction = direction.flip())
}

@Serializable
data class DiscoverFilter(
    // /api/v1/languages
    val language: String? = null,
    val genreIds: List<Int>? = null,
    val networkIds: List<Int>? = null,
    // Sahra: production companies (films only) and the original TV network (series only)
    val studioIds: List<Int>? = null,
    val tvNetworkId: Int? = null,
    // /api/v1/search/keyword
    val keywordIds: List<Int>? = null,
    val excludeKeywordIds: List<Int>? = null,
    val sortBy: DiscoverSortAndDirection? = null,
//    val firstAirDateGte: LocalDate? = null,
//    val firstAirDateLte: LocalDate? = null,
    val withRuntimeGte: Duration? = null,
    val withRuntimeLte: Duration? = null,
    val voteAverageGte: Int? = null,
    val voteAverageLte: Int? = null,
    val voteCountGte: Int? = null,
    val voteCountLte: Int? = null,
    // /api/v1/watchproviders/regions
    val watchRegion: String? = null, // US
    // networkIds?
    // val watchProviders: String? = null,
    val status: List<TvShowStatus>? = null,
    val certification: List<String>? = null,
    // Wholphin Lab: only titles released from this year until today (e.g. 1960 = "1960+")
    // Wholphin Lab: titles before 1990 hidden by default; clear the Era filter to see them (search ignores it)
    val fromYear: Int? = labDefaultFromYear(),
//    val certificationGte: String? = null,
//    val certificationLte: String? = null,
//    val certificationCountry: String? = null, // US
//    val certificationMatchExact: Boolean? = null,
) {
    /**
     * Returns how many of filters are actually being used in this
     */
    fun countFilters(filterOptions: List<DiscoverFilterBy<*>>): Int {
        var count = 0
        filterOptions.forEach {
            if (it.get(this) != null) count++
        }
        return count
    }

    /**
     * Clear all the values for the given filters
     */
    fun delete(filterOptions: List<DiscoverFilterBy<*>>): DiscoverFilter {
        var newFilter = this
        filterOptions.forEach {
            newFilter = it.set(null, newFilter)
        }
        return newFilter
    }

    suspend fun discoverTv(
        searchApi: SearchApi,
        page: Int,
    ): DiscoverTvGet200Response =
        searchApi.discoverTvGet(
            page = page,
            language = language,
            genre = genreIds?.joinToString("|") { it.toString() }, // Lab: any of the genres, not all
            network = tvNetworkId,
            keywords = keywordIds?.joinToString(",") { it.toString() },
            excludeKeywords = com.github.damontecres.wholphin.util.LabSafety.excludeKeywords(excludeKeywordIds),
            sortBy = sortBy?.key(true),
            firstAirDateGte = fromYear?.let { "$it-01-01" },
            withRuntimeGte = withRuntimeGte?.inWholeMinutes?.toInt(),
            withRuntimeLte = withRuntimeLte?.inWholeMinutes?.toInt(),
            voteAverageGte = voteAverageGte,
            voteAverageLte = voteAverageLte,
            voteCountGte = voteCountGte ?: com.github.damontecres.wholphin.util.LabSafety.MIN_VOTES,
            voteCountLte = voteCountLte,
            watchRegion = networkIds?.let { "SA" },
            watchProviders = networkIds?.joinToString("|") { it.toString() },
            status = status?.joinToString("|") { it.ordinal.toString() },
            certification = certification?.joinToString("|"),
//            certificationGte = certificationGte,
//            certificationLte = certificationLte,
            certificationCountry = certification?.let { "US" },
            certificationMode = certification?.let { CertificationModeDiscoverTvGet.EXACT },
        )

    suspend fun discoverMovies(
        searchApi: SearchApi,
        page: Int,
    ): DiscoverMoviesGet200Response =
        searchApi.discoverMoviesGet(
            page = page,
            language = language,
            genre = genreIds?.joinToString("|") { it.toString() }, // Lab: any of the genres, not all
            studio = studioIds?.joinToString("|") { it.toString() },
            keywords = keywordIds?.joinToString(",") { it.toString() },
            excludeKeywords = com.github.damontecres.wholphin.util.LabSafety.excludeKeywords(excludeKeywordIds),
            sortBy = sortBy?.key(false),
            primaryReleaseDateGte = fromYear?.let { "$it-01-01" },
            withRuntimeGte = withRuntimeGte?.inWholeMinutes?.toInt(),
            withRuntimeLte = withRuntimeLte?.inWholeMinutes?.toInt(),
            voteAverageGte = voteAverageGte,
            voteAverageLte = voteAverageLte,
            voteCountGte = voteCountGte ?: com.github.damontecres.wholphin.util.LabSafety.MIN_VOTES,
            voteCountLte = voteCountLte,
            // TODO
//            watchRegion = watchRegion,
            watchRegion = networkIds?.let { "SA" },
            watchProviders = networkIds?.joinToString("|") { it.toString() },
//            status = status,
            certification = certification?.joinToString("|"),
//            certificationGte = certificationGte,
//            certificationLte = certificationLte,
            certificationCountry = certification?.let { "US" },
            certificationMode = certification?.let { SearchApi.CertificationModeDiscoverMoviesGet.EXACT },
        )
}

val discoverMovieFilters =
    listOf(
        DiscoverMovieGenreFilter,
        DiscoverEraFilter,
        DiscoverRatingFilter,
        DiscoverMovieStudiosFilter,
        DiscoverMovieContentRatingFilter,
    )

val discoverTvFilters =
    listOf(
        DiscoverTvGenreFilter,
        DiscoverEraFilter,
        DiscoverRatingFilter,
        DiscoverTvStudiosFilter,
        DiscoverTvContentRatingFilter,
        DiscoverTvStatusFilter,
    )

/**
 * A way to filter discover
 *
 * Gets and sets values within a [DiscoverFilter]
 */
sealed interface DiscoverFilterBy<T> : FilterBy<DiscoverFilter, T>

data object DiscoverMovieGenreFilter : DiscoverFilterBy<List<Int>> {
    override val stringRes: Int = R.string.genres

    override val supportMultiple: Boolean = true

    override fun get(filter: DiscoverFilter): List<Int>? = filter.genreIds

    override fun set(
        value: List<Int>?,
        filter: DiscoverFilter,
    ): DiscoverFilter = filter.copy(genreIds = value)
}

data object DiscoverTvGenreFilter : DiscoverFilterBy<List<Int>> {
    override val stringRes: Int = R.string.genres

    override val supportMultiple: Boolean = true

    override fun get(filter: DiscoverFilter): List<Int>? = filter.genreIds

    override fun set(
        value: List<Int>?,
        filter: DiscoverFilter,
    ): DiscoverFilter = filter.copy(genreIds = value)
}

data object DiscoverMovieStudiosFilter : DiscoverFilterBy<List<Int>> {
    override val stringRes: Int = R.string.studios

    override val supportMultiple: Boolean = true

    override fun get(filter: DiscoverFilter): List<Int>? = filter.networkIds

    override fun set(
        value: List<Int>?,
        filter: DiscoverFilter,
    ): DiscoverFilter = filter.copy(networkIds = value)
}

data object DiscoverTvStudiosFilter : DiscoverFilterBy<List<Int>> {
    override val stringRes: Int = R.string.studios

    override val supportMultiple: Boolean = true

    override fun get(filter: DiscoverFilter): List<Int>? = filter.networkIds

    override fun set(
        value: List<Int>?,
        filter: DiscoverFilter,
    ): DiscoverFilter = filter.copy(networkIds = value)
}

data object DiscoverTvStatusFilter : DiscoverFilterBy<List<TvShowStatus>> {
    override val stringRes: Int = R.string.production_status

    override val supportMultiple: Boolean = true

    override fun get(filter: DiscoverFilter): List<TvShowStatus>? = filter.status

    override fun set(
        value: List<TvShowStatus>?,
        filter: DiscoverFilter,
    ): DiscoverFilter = filter.copy(status = value)
}

data object DiscoverMovieContentRatingFilter : DiscoverFilterBy<List<String>> {
    override val stringRes: Int = R.string.official_rating

    override val supportMultiple: Boolean = true

    override fun get(filter: DiscoverFilter): List<String>? = filter.certification

    override fun set(
        value: List<String>?,
        filter: DiscoverFilter,
    ): DiscoverFilter = filter.copy(certification = value)
}

data object DiscoverTvContentRatingFilter : DiscoverFilterBy<List<String>> {
    override val stringRes: Int = R.string.official_rating

    override val supportMultiple: Boolean = true

    override fun get(filter: DiscoverFilter): List<String>? = filter.certification

    override fun set(
        value: List<String>?,
        filter: DiscoverFilter,
    ): DiscoverFilter = filter.copy(certification = value)
}

data object DiscoverRatingFilter : DiscoverFilterBy<Int> {
    override val stringRes: Int = R.string.community_rating

    override val supportMultiple: Boolean = true

    override fun get(filter: DiscoverFilter): Int? = filter.voteAverageGte

    override fun set(
        value: Int?,
        filter: DiscoverFilter,
    ): DiscoverFilter = filter.copy(voteAverageGte = value)
}

/** Wholphin Lab: "1960+" = from 1960 until today. */
data object DiscoverEraFilter : DiscoverFilterBy<Int> {
    override val stringRes: Int = R.string.lab_era

    override val supportMultiple: Boolean = false

    override fun get(filter: DiscoverFilter): Int? = filter.fromYear

    override fun set(
        value: Int?,
        filter: DiscoverFilter,
    ): DiscoverFilter = filter.copy(fromYear = value)
}


/** Wholphin Lab: default "Era (from)" for browse and home rows. */
const val LAB_DEFAULT_FROM_YEAR = 1990

/** The standing "nothing before 1990" rule, or null when it is switched off in Settings. */
fun labDefaultFromYear(): Int? = LAB_DEFAULT_FROM_YEAR.takeIf { LabSettings.hideOld }
