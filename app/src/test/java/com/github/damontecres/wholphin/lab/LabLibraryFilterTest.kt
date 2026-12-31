package com.github.damontecres.wholphin.lab

import com.github.damontecres.wholphin.ui.lab.labLibraryRequest
import com.github.damontecres.wholphin.ui.lab.labLibraryRowOrder
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.NavDrawerItem
import com.github.damontecres.wholphin.ui.nav.ServerNavDrawerItem
import com.github.damontecres.wholphin.util.LabHidden
import com.github.damontecres.wholphin.util.LabRatingFilter
import io.mockk.every
import io.mockk.mockk
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jellyfin.sdk.model.api.CollectionType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.UUID

/** Your own library shows everything; the rating limit belongs to Discover. */
class LabLibraryFilterTest {
    private val rated = UUID.randomUUID()
    private val unrated = UUID.randomUUID()
    private var sent: Request? = null

    @Before
    fun setUp() {
        LabRatingFilter.enabled = true
        LabHidden.unhide(null, rated)
    }

    @After
    fun tearDown() = LabHidden.unhide(null, rated)

    private fun fetch(
        url: String,
        body: String,
    ): String {
        val chain = mockk<Interceptor.Chain>()
        every { chain.request() } returns Request.Builder().url(url).build()
        every { chain.proceed(any()) } answers {
            sent = firstArg()
            Response
                .Builder()
                .request(firstArg())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody())
                .build()
        }
        return LabRatingFilter.intercept(chain).body.string()
    }

    private fun json(id: UUID) = id.toString().replace("-", "")

    private val items get() = """[{"Id":"${json(rated)}","Type":"Movie","CommunityRating":4.1},{"Id":"${json(unrated)}","Type":"Movie"}]"""

    @Test
    fun `low rated and unrated films stay in the library`() {
        val body = """{"Items":$items,"TotalRecordCount":2}"""
        assertEquals(body, fetch("http://server/Items?includeItemTypes=Movie", body))
        assertNull(sent!!.url.queryParameter("minCommunityRating"))
        assertEquals(items, fetch("http://server/Items/Latest", items))
    }

    @Test
    fun `titles you hid are still dropped and the count follows`() {
        LabHidden.hide(null, rated)
        assertEquals(
            """{"Items":[{"Id":"${json(unrated)}","Type":"Movie"}],"TotalRecordCount":1}""",
            fetch("http://server/Items?includeItemTypes=Movie", """{"Items":$items,"TotalRecordCount":2}"""),
        )
    }

    @Test
    fun `library request has no rating limit`() {
        assertNull(labLibraryRequest(UUID.randomUUID()).minCommunityRating)
    }

    @Test
    fun `rows are films then series then anime`() {
        fun library(
            name: String,
            type: CollectionType,
        ) = ServerNavDrawerItem(UUID.randomUUID(), name, Destination.Favorites, type)
        val drawer =
            listOf(
                NavDrawerItem.Favorites,
                library("Anime", CollectionType.TVSHOWS),
                library("Music", CollectionType.MUSIC),
                library("Shows", CollectionType.TVSHOWS),
                library("Movies", CollectionType.MOVIES),
            )
        assertEquals(listOf("Movies", "Shows", "Anime"), labLibraryRowOrder(drawer).map { it.name })
    }
}
