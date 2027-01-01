package com.github.damontecres.wholphin.lab

import com.github.damontecres.wholphin.api.seerr.model.Company
import com.github.damontecres.wholphin.api.seerr.model.CreditCast
import com.github.damontecres.wholphin.api.seerr.model.CreditCrew
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.lab.LabNameResults
import com.github.damontecres.wholphin.ui.lab.LabNameSection
import com.github.damontecres.wholphin.ui.lab.LabNames
import com.github.damontecres.wholphin.ui.lab.LabPersonResult
import com.github.damontecres.wholphin.ui.lab.LabStudio
import com.github.damontecres.wholphin.ui.lab.LabStudioResult
import com.github.damontecres.wholphin.ui.lab.sections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabNameSearchTest {
    private fun item(
        title: String,
        votes: Int = 1000,
        type: SeerrItemType = SeerrItemType.MOVIE,
    ) = DiscoverItem(title.hashCode(), type, title, null, null, SeerrAvailability.UNKNOWN, null, null, null, null, null, voteCount = votes)

    @Test
    fun personNames() {
        assertTrue(LabNames.matchesPerson("tarantino", "Quentin Tarantino"))
        assertTrue(LabNames.matchesPerson("Quentin Tarantino", "Quentin Tarantino"))
        assertTrue(LabNames.matchesPerson("quentin tar", "Quentin Tarantino"))
        assertTrue(LabNames.matchesPerson("almodovar", "Pedro Almodóvar"))
        assertFalse(LabNames.matchesPerson("dune", "June Dunet"))
        assertFalse(LabNames.matchesPerson("it", "It Person"))
        assertFalse(LabNames.matchesPerson("", "Anyone"))
    }

    @Test
    fun studios() {
        assertEquals(213, LabNames.knownStudio("Netflix")?.networkId)
        assertEquals(49, LabNames.knownStudio(" hbo ")?.networkId)
        assertEquals(2552, LabNames.knownStudio("Apple TV+")?.networkId)
        assertEquals(listOf(174), LabNames.knownStudio("Warner Bros.")?.companyIds)
        assertNull(LabNames.knownStudio("tarantino"))

        val companies = listOf(Company(1, name = "Legendary Pictures"), Company(2, name = "Legendary Ladies"), Company(3, name = "Legendary Entertainment"))
        assertEquals(LabStudio("Legendary Pictures", listOf(1, 3)), LabNames.studioFrom("legendary", companies))
        assertEquals(listOf(10342), LabNames.studioFrom("ghibli", listOf(Company(10342, name = "Studio Ghibli")))?.companyIds)
        assertNull(LabNames.studioFrom("studio", companies))
    }

    @Test
    fun studioSearchIgnoresStandingRules() {
        val filter = LabStudio("A24", listOf(41077)).filter()
        assertNull(filter.fromYear)
        assertNull(filter.voteAverageGte)
        assertEquals(listOf(41077), filter.studioIds)
    }

    @Test
    fun knownTitlesWin() {
        assertTrue(LabNames.hasKnownTitle("green", listOf(item("The Green Mile"))))
        assertFalse(LabNames.hasKnownTitle("green", listOf(item("Greenland"))))
        assertFalse(LabNames.hasKnownTitle("tarantino", listOf(item("QT8: Quentin Tarantino", votes = 40))))
    }

    @Test
    fun credits() {
        assertTrue(LabNames.isGuest(CreditCast(id = 1, mediaType = "tv", character = "Self - Guest")))
        assertTrue(LabNames.isGuest(CreditCast(id = 1, mediaType = "tv", character = "", genreIds = listOf(10767))))
        assertFalse(LabNames.isGuest(CreditCast(id = 1, mediaType = "movie", character = "Jimmie Dimmick")))
        assertFalse(LabNames.isGuest(CreditCast(id = 1, mediaType = "movie", character = "Selfridge")))
        assertTrue(LabNames.isDirecting(CreditCrew(id = 1, job = "Director")))
        assertFalse(LabNames.isDirecting(CreditCrew(id = 1, job = "Director of Photography")))
    }

    @Test
    fun rowOrderFollowsTheDepartment() {
        val a = listOf(item("a"))
        val b = listOf(item("b"))
        val c = listOf(item("c"))
        assertEquals(listOf("Directed", "Acted in"), LabNames.personRows("Directing", a, b, c).map { it.first })
        assertEquals(listOf("Acted in", "Directed"), LabNames.personRows("Acting", a, b, c).map { it.first })
        assertEquals(listOf("Worked on"), LabNames.personRows("Sound", emptyList(), emptyList(), c).map { it.first })
        assertEquals(listOf("Worked on"), LabNames.personRows("Directing", emptyList(), emptyList(), c).map { it.first })
    }

    @Test
    fun sectionOrder() {
        val person = LabPersonResult(item("Eva Green", type = SeerrItemType.PERSON), "Actor", listOf("Acted in" to listOf(item("Casino Royale"))))
        val studio = LabStudioResult(LabStudio("HBO", networkId = 49), emptyList(), listOf(item("The Wire", type = SeerrItemType.TV)))

        fun titles(results: LabNameResults) =
            results.sections().map {
                when (it) {
                    is LabNameSection.Header -> it.name
                    is LabNameSection.Titles -> it.title
                    is LabNameSection.People -> "People"
                }
            }
        val mile = listOf(item("The Green Mile"))
        assertEquals(listOf("Titles with this name", "Eva Green", "Acted in"), titles(LabNameResults(mile, person)))
        assertEquals(listOf("Eva Green", "Acted in", "Titles with this name"), titles(LabNameResults(mile, person, namesFirst = true)))
        assertEquals(listOf("HBO", "Series from HBO"), titles(LabNameResults(emptyList(), studio = studio, namesFirst = true)))
        assertEquals(listOf("Results"), titles(LabNameResults(mile)))
        assertTrue(LabNameResults(emptyList()).isEmpty)
    }
}
