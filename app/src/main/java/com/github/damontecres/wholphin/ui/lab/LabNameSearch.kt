package com.github.damontecres.wholphin.ui.lab

import com.github.damontecres.wholphin.api.seerr.model.Company
import com.github.damontecres.wholphin.api.seerr.model.CreditCast
import com.github.damontecres.wholphin.api.seerr.model.CreditCrew
import com.github.damontecres.wholphin.data.filter.DiscoverFilter
import com.github.damontecres.wholphin.data.filter.DiscoverSort
import com.github.damontecres.wholphin.data.filter.DiscoverSortAndDirection
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.DiscoverRequestType
import com.github.damontecres.wholphin.util.LabSafety
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import timber.log.Timber
import java.text.Normalizer
import javax.inject.Inject
import javax.inject.Singleton

/** A film studio, a TV network or both. Films are found by company, series by network. */
data class LabStudio(
    val name: String,
    val companyIds: List<Int> = emptyList(),
    val networkId: Int? = null,
) {
    /** Name search ignores the standing 1990 and rating rules; a few votes keep out empty entries. */
    fun filter() =
        DiscoverFilter(
            studioIds = companyIds.ifEmpty { null },
            tvNetworkId = networkId,
            fromYear = null,
            voteCountGte = MIN_STUDIO_VOTES,
            sortBy = DiscoverSortAndDirection(DiscoverSort.POPULARITY),
        )

    /** Everything from this studio on one page */
    fun destination(type: SeerrItemType): Destination =
        Destination.DiscoverMoreResult(
            type = if (type == SeerrItemType.TV) DiscoverRequestType.DISCOVER_TV else DiscoverRequestType.DISCOVER_MOVIES,
            startIndex = 0,
            initialFilter = filter(),
            titleOverride = StringStringProvider(name),
        )

    private companion object {
        const val MIN_STUDIO_VOTES = 10
    }
}

data class LabPersonResult(
    val person: DiscoverItem,
    val role: String?,
    /** Row title to titles, in the order to show them */
    val rows: List<Pair<String, List<DiscoverItem>>>,
)

data class LabStudioResult(
    val studio: LabStudio,
    val films: List<DiscoverItem>,
    val series: List<DiscoverItem>,
)

data class LabNameResults(
    val titles: List<DiscoverItem>,
    val person: LabPersonResult? = null,
    val studio: LabStudioResult? = null,
    /** Other people with the same name */
    val people: List<DiscoverItem> = emptyList(),
    /** False when the words are also a well-known title: then titles come first */
    val namesFirst: Boolean = false,
    /** The words are the name of a well-known studio or service */
    val studioFirst: Boolean = false,
) {
    val hasNames: Boolean get() = person != null || studio != null || people.isNotEmpty()
    val isEmpty: Boolean get() = titles.isEmpty() && !hasNames
}

/** The matching rules, without any network access. */
object LabNames {
    private const val KNOWN_VOTES = LabSafety.MIN_VOTES
    private val marks = Regex("\\p{M}+")
    private val separators = Regex("[^\\p{L}\\p{N}+]+")
    private val genericWords =
        setOf("the", "studio", "studios", "picture", "pictures", "film", "films", "entertainment", "production", "productions", "animation", "company")
    private val guest = Regex("\\b(self|himself|herself|themselves|archive footage)\\b", RegexOption.IGNORE_CASE)

    /** News, reality and talk shows */
    private val guestGenres = setOf(10763, 10764, 10767)

    /** Ids from Seerr's own studio and network lists */
    private val known =
        listOf(
            LabStudio("Netflix", networkId = 213) to setOf("netflix"),
            LabStudio("Disney", listOf(2), 2739) to setOf("disney", "disney+", "disney plus", "walt disney"),
            LabStudio("Prime Video", networkId = 1024) to setOf("prime video", "amazon", "amazon prime"),
            LabStudio("Apple TV+", networkId = 2552) to setOf("apple", "apple tv", "apple tv+", "apple tv plus"),
            LabStudio("Hulu", networkId = 453) to setOf("hulu"),
            LabStudio("HBO", networkId = 49) to setOf("hbo"),
            LabStudio("Discovery+", networkId = 4353) to setOf("discovery+", "discovery plus"),
            LabStudio("ABC", networkId = 2) to setOf("abc"),
            LabStudio("FOX", networkId = 19) to setOf("fox"),
            LabStudio("Cinemax", networkId = 359) to setOf("cinemax"),
            LabStudio("AMC", networkId = 174) to setOf("amc"),
            LabStudio("Showtime", networkId = 67) to setOf("showtime"),
            LabStudio("Starz", networkId = 318) to setOf("starz"),
            LabStudio("The CW", networkId = 71) to setOf("the cw", "cw"),
            LabStudio("NBC", networkId = 6) to setOf("nbc"),
            LabStudio("CBS", networkId = 16) to setOf("cbs"),
            LabStudio("Paramount", listOf(4), 4330) to setOf("paramount", "paramount+", "paramount plus", "paramount pictures"),
            LabStudio("BBC One", networkId = 4) to setOf("bbc", "bbc one"),
            LabStudio("Cartoon Network", networkId = 56) to setOf("cartoon network"),
            LabStudio("Adult Swim", networkId = 80) to setOf("adult swim"),
            LabStudio("Nickelodeon", networkId = 13) to setOf("nickelodeon"),
            LabStudio("Peacock", networkId = 3353) to setOf("peacock"),
            LabStudio("20th Century Studios", listOf(127928)) to setOf("20th century", "20th century studios"),
            LabStudio("Sony Pictures", listOf(34)) to setOf("sony", "sony pictures"),
            LabStudio("Warner Bros.", listOf(174)) to setOf("warner", "warner bros", "warner brothers", "warner bros pictures"),
            LabStudio("Universal", listOf(33)) to setOf("universal", "universal pictures"),
            LabStudio("Pixar", listOf(3)) to setOf("pixar"),
            LabStudio("DreamWorks", listOf(521)) to setOf("dreamworks", "dreamworks animation"),
            LabStudio("Marvel Studios", listOf(420)) to setOf("marvel", "marvel studios"),
            LabStudio("DC", listOf(9993)) to setOf("dc", "dc comics"),
            LabStudio("A24", listOf(41077)) to setOf("a24"),
        )

    /** Lower case, no accents, no punctuation */
    fun normalize(text: String): String =
        Normalizer
            .normalize(text, Normalizer.Form.NFD)
            .replace(marks, "")
            .lowercase()
            .replace(separators, " ")
            .trim()

    fun knownStudio(query: String): LabStudio? = normalize(query).let { q -> known.firstOrNull { q in it.second }?.first }

    /** Every word of the query is a word of the name; the last one may still be half typed. */
    fun matchesPerson(
        query: String,
        name: String?,
    ): Boolean {
        val words = normalize(query).split(' ').filter { it.isNotEmpty() }
        val nameWords = normalize(name.orEmpty()).split(' ')
        if (words.isEmpty() || words.sumOf { it.length } < 3) return false
        return words.withIndex().all { (i, word) ->
            word in nameWords || (i == words.lastIndex && i > 0 && nameWords.any { it.startsWith(word) })
        }
    }

    private fun studioCore(name: String) = normalize(name).split(' ').filterNot { it in genericWords }.joinToString(" ")

    /** One studio is often several companies ("Lionsgate", "Lionsgate Films"). */
    fun studioFrom(
        query: String,
        companies: List<Company>,
    ): LabStudio? {
        val core = studioCore(query)
        if (core.length < 3) return null
        val matches = companies.filter { it.id != null && studioCore(it.name.orEmpty()) == core }.take(5)
        if (matches.isEmpty()) return null
        return LabStudio(matches.first().name!!, matches.map { it.id!! })
    }

    /** Is there a well-known film or series called this? */
    fun hasKnownTitle(
        query: String,
        titles: List<DiscoverItem>,
    ): Boolean {
        val q = " ${normalize(query)} "
        return titles.any { item ->
            (item.voteCount ?: 0) >= KNOWN_VOTES && listOf(item.title, item.originalTitle).any { it != null && q in " ${normalize(it)} " }
        }
    }

    fun isExactKnownTitle(
        query: String,
        titles: List<DiscoverItem>,
    ): Boolean {
        val q = normalize(query)
        return titles.any { (it.voteCount ?: 0) >= KNOWN_VOTES && (normalize(it.title.orEmpty()) == q || normalize(it.originalTitle.orEmpty()) == q) }
    }

    /** As themselves on a talk show or in old footage, not a role */
    fun isGuest(credit: CreditCast): Boolean =
        guest.containsMatchIn(credit.character.orEmpty()) || (credit.mediaType == "tv" && credit.genreIds.orEmpty().any { it in guestGenres })

    fun isDirecting(credit: CreditCrew): Boolean = credit.job == "Director" || credit.job == "Co-Director"

    /** TMDB department to the word shown under the name */
    fun role(department: String?): String? =
        when (department) {
            null, "" -> null
            "Directing" -> "Director"
            "Acting" -> "Actor"
            "Writing" -> "Writer"
            "Production" -> "Producer"
            "Sound" -> "Music and sound"
            "Camera" -> "Cinematographer"
            else -> department
        }

    /** What the person is known for comes first. */
    fun personRows(
        department: String?,
        directed: List<DiscoverItem>,
        acted: List<DiscoverItem>,
        other: List<DiscoverItem>,
    ): List<Pair<String, List<DiscoverItem>>> {
        val directedRow = "Directed" to directed
        val actedRow = "Acted in" to acted
        // A composer or writer has neither; for directors and actors it would only be noise
        val otherRow = "Worked on" to other
        return when {
            department == "Directing" -> listOf(directedRow, actedRow)
            department == "Acting" || department.isNullOrEmpty() -> listOf(actedRow, directedRow)
            else -> listOf(otherRow, directedRow, actedRow)
        }.filter { it.second.isNotEmpty() }
            .ifEmpty { listOf(otherRow).filter { it.second.isNotEmpty() } }
    }
}

/**
 * Sahra search: titles, plus the work of the actor, director, studio or
 * network whose name was typed. Everything comes from Seerr (TMDB).
 */
@Singleton
class LabNameSearch
    @Inject
    constructor(
        private val seerrService: SeerrService,
    ) {
        suspend fun search(query: String): LabNameResults =
            coroutineScope {
                val known = LabNames.knownStudio(query)
                val companies =
                    async {
                        if (known != null) emptyList() else optional("companies") { seerrService.api.searchApi.searchCompanyGet(query = query).results }.orEmpty()
                    }
                val found = seerrService.search(query).map { seerrService.createDiscoverItem(it) }
                val titles = found.filter { it.type == SeerrItemType.MOVIE || it.type == SeerrItemType.TV }

                // TMDB also finds people by their Arabic name but answers with the Latin one,
                // so for those its own first result is trusted instead of comparing letters
                val latin = query.any { it in 'a'..'z' || it in 'A'..'Z' }
                val people =
                    found.withIndex().filter { (index, item) ->
                        item.type == SeerrItemType.PERSON &&
                            (LabNames.matchesPerson(query, item.title) || (!latin && query.any(Char::isLetter) && index == 0))
                    }.map { it.value }

                val person = async { people.firstOrNull()?.let { optional("person") { person(it) } } }
                val studio =
                    async {
                        val match =
                            known ?: if (LabNames.isExactKnownTitle(query, titles)) null else LabNames.studioFrom(query, companies.await())
                        match?.let { studio(it) }
                    }
                val personResult = person.await()
                LabNameResults(
                    titles = titles,
                    person = personResult,
                    studio = studio.await(),
                    people = if (personResult != null) people.drop(1) else people,
                    namesFirst = known != null || !LabNames.hasKnownTitle(query, titles),
                    studioFirst = known != null,
                )
            }

        private suspend fun person(person: DiscoverItem): LabPersonResult? =
            coroutineScope {
                val details = async { optional("person details") { seerrService.api.personApi.personPersonIdGet(personId = person.id) } }
                val credits = seerrService.api.personApi.personPersonIdCombinedCreditsGet(personId = person.id)
                val cast = credits.cast.orEmpty().filter { it.id != null }
                val crew = credits.crew.orEmpty().filter { it.id != null }
                val (directing, otherCrew) = crew.partition(LabNames::isDirecting)
                val department = details.await()?.knownForDepartment
                val rows =
                    LabNames.personRows(
                        department = department,
                        directed = directing.map { seerrService.createDiscoverItem(it) }.bestKnown(),
                        acted = cast.filterNot(LabNames::isGuest).map { seerrService.createDiscoverItem(it) }.bestKnown(),
                        other = otherCrew.map { seerrService.createDiscoverItem(it) }.bestKnown(),
                    )
                if (rows.isEmpty()) null else LabPersonResult(person, LabNames.role(department), rows)
            }

        private suspend fun studio(studio: LabStudio): LabStudioResult? =
            coroutineScope {
                LabSafety.ensureKeywords(seerrService.api.searchApi)
                val films =
                    async {
                        if (studio.companyIds.isEmpty()) return@async emptyList()
                        optional("studio films") { studio.filter().discoverMovies(seerrService.api.searchApi, 1).results }
                            .orEmpty()
                            .map { seerrService.createDiscoverItem(it) }
                            .shown()
                    }
                val series =
                    async {
                        if (studio.networkId == null) return@async emptyList()
                        optional("network series") { studio.filter().discoverTv(seerrService.api.searchApi, 1).results }
                            .orEmpty()
                            .map { seerrService.createDiscoverItem(it) }
                            .shown()
                    }
                LabStudioResult(studio, films.await(), series.await()).takeIf { it.films.isNotEmpty() || it.series.isNotEmpty() }
            }

        private fun List<DiscoverItem>.shown() = filterNot { LabSafety.isBlocked(it) }.distinctBy { it.type to it.id }

        private fun List<DiscoverItem>.bestKnown() =
            filter { it.type == SeerrItemType.MOVIE || it.type == SeerrItemType.TV }
                .shown()
                .sortedByDescending { it.voteCount ?: 0 }
                .take(MAX_ROW)

        /** The title results must not disappear because a side lookup failed. */
        private suspend fun <T> optional(
            what: String,
            block: suspend () -> T,
        ): T? =
            try {
                block()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Name search: %s failed", what)
                null
            }

        private companion object {
            const val MAX_ROW = 40
        }
    }
