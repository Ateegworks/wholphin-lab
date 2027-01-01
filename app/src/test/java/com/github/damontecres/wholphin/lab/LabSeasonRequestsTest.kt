package com.github.damontecres.wholphin.lab

import com.github.damontecres.wholphin.api.seerr.model.MediaInfo
import com.github.damontecres.wholphin.api.seerr.model.MediaRequest
import com.github.damontecres.wholphin.api.seerr.model.Season
import com.github.damontecres.wholphin.api.seerr.model.TvDetails
import com.github.damontecres.wholphin.api.seerr.model.User
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.ui.detail.discover.RequestSeason
import com.github.damontecres.wholphin.ui.lab.LabSeasonRequestState
import com.github.damontecres.wholphin.ui.lab.activeRequests
import com.github.damontecres.wholphin.ui.lab.canDownload
import com.github.damontecres.wholphin.ui.lab.labRequestSeasons
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LabSeasonRequestsTest {
    private val me = 7

    private fun request(
        id: Int,
        status: RequestStatus,
        vararg numbers: Int,
        by: Int = me,
    ): MediaRequest {
        val user = mockk<User> { every { this@mockk.id } returns by }
        return MediaRequest(
            id = id,
            status = status.status,
            is4k = false,
            requestedBy = user,
            seasons = numbers.map { Season(seasonNumber = it, status = status.status) },
        )
    }

    /** Specials plus four seasons, as Seerr returns them */
    private fun seasons(
        requests: List<MediaRequest> = emptyList(),
        vararg available: Pair<Int, SeerrAvailability>,
    ): List<RequestSeason> {
        val info = MediaInfo(requests = requests, seasons = available.map { Season(seasonNumber = it.first, status = it.second.status) })
        return labRequestSeasons(
            TvDetails(id = 1, seasons = (0..4).map { Season(seasonNumber = it, episodeCount = 10) }, mediaInfo = info),
            is4k = false,
            currentUserId = me,
        )
    }

    private fun List<RequestSeason>.free() = filter { it.canDownload }.mapNotNull { it.season.seasonNumber }.filter { it > 0 }

    @Test
    fun `after one season is downloaded the others can be requested`() {
        val seasons = seasons(listOf(request(1, RequestStatus.COMPLETED, 1)), 1 to SeerrAvailability.AVAILABLE)
        assertEquals(listOf(2, 3, 4), seasons.free())
        val missing = LabSeasonRequestState(seasons = seasons, requestEnabled = true).missing(setOf(1))
        assertEquals(listOf(2, 3, 4), missing.map { it.season.seasonNumber })
    }

    @Test
    fun `a season being downloaded is shown as requested and the others stay free`() {
        val seasons = seasons(listOf(request(1, RequestStatus.APPROVED, 2)), 2 to SeerrAvailability.PROCESSING)
        assertEquals(listOf(1, 3, 4), seasons.free())
        val missing = LabSeasonRequestState(seasons = seasons, requestEnabled = true).missing(emptySet())
        assertEquals(listOf(1, 2, 3, 4), missing.map { it.season.seasonNumber })
        assertFalse(missing[1].canDownload)
    }

    @Test
    fun `a season deleted from the library can be requested again`() {
        val seasons = seasons(listOf(request(1, RequestStatus.COMPLETED, 1)), 1 to SeerrAvailability.DELETED)
        assertTrue(1 in seasons.free())
    }

    @Test
    fun `a new request wins over an older finished one`() {
        val seasons = seasons(listOf(request(1, RequestStatus.COMPLETED, 1), request(2, RequestStatus.PENDING, 1)))
        assertEquals(RequestStatus.PENDING, seasons.first { it.season.seasonNumber == 1 }.status)
        assertFalse(1 in seasons.free())
    }

    @Test
    fun `only my own waiting request can be edited`() {
        fun editable(by: Int) = seasons(listOf(request(1, RequestStatus.PENDING, 3, by = by))).first { it.season.seasonNumber == 3 }.editable
        assertTrue(editable(me))
        assertFalse(editable(99))
    }

    @Test
    fun `nothing is offered without the permission to request`() {
        assertEquals(emptyList<RequestSeason>(), LabSeasonRequestState(seasons = seasons()).missing(emptySet()))
    }

    @Test
    fun `finished and declined requests are not offered for cancelling`() {
        val all = listOf(request(1, RequestStatus.COMPLETED, 1), request(2, RequestStatus.APPROVED, 2), request(3, RequestStatus.DECLINED, 3))
        assertEquals(listOf(2), all.activeRequests().map { it.id })
    }
}
