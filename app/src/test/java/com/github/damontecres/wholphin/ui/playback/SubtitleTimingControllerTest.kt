package com.github.damontecres.wholphin.ui.playback

import android.app.Application
import androidx.media3.common.text.Cue
import com.github.damontecres.wholphin.services.subsync.SubtitleSyncService
import com.github.damontecres.wholphin.services.subsync.SubtitleText
import com.github.damontecres.wholphin.services.subsync.SubtitleTiming
import com.github.damontecres.wholphin.services.subsync.SyncResult
import com.github.damontecres.wholphin.services.subsync.TimingPoint
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import okio.Buffer
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SubtitleTimingControllerTest {
    private val srt =
        "1\n00:00:10,000 --> 00:00:12,000\nمرحبا\n\n2\n00:00:11,000 --> 00:00:13,000\n<i>أهلا</i>\n\n3\n00:01:00,000 --> 00:01:02,000\n[باب يغلق]\n"
    private val text = SubtitleText.parse(srt.toByteArray())
    private val track = SubtitleTrack(UUID.randomUUID(), "source", 3, external = true, durationMs = 600_000)
    private val saved = HashMap<String, SubtitleTiming>()
    private val service =
        mockk<SubtitleSyncService> {
            coEvery { subtitle(any(), any(), any()) } returns text
            every { load(any()) } answers { saved[firstArg()] }
            every { save(any(), any()) } answers { saved[firstArg()] = secondArg() }
        }
    private var position = 0L
    private var shown: List<String> = emptyList()
    private var restored = 0

    private fun TestScope.controller() =
        SubtitleTimingController(
            backgroundScope,
            service,
            { position },
            { cues: List<Cue> -> shown = cues.map { it.text.toString() } },
            { restored++ },
        )

    @Test
    fun `reads lines and leaves sound descriptions out of the dialogue`() {
        assertEquals(3, text.lines.size)
        assertEquals(2, text.dialogue().size)
        assertEquals(listOf("مرحبا", "أهلا"), text.at(11_500).flatMap { it.cues }.map { it.text.toString() })
        assertTrue(text.at(12_000).size == 1)
        assertTrue(text.at(30_000).isEmpty())
    }

    @Test
    fun `reads the sound the server sends`() {
        val wav =
            Buffer()
                .writeUtf8("RIFF")
                .writeIntLe(0)
                .writeUtf8("WAVEfmt ")
                .writeIntLe(16)
                .write(ByteArray(16))
                .writeUtf8("LIST")
                .writeIntLe(4)
                .writeUtf8("INFO")
                .writeUtf8("data")
                .writeIntLe(-1)
                .writeShortLe(5)
                .writeShortLe(-7)
        assertArrayEquals(shortArrayOf(5, -7), SubtitleSyncService.readWav(wav, 100))
    }

    @Test
    fun `manual shift shows lines at the new time, also after seeking back`() =
        runTest {
            val controller = controller()
            controller.onTrack(track, automatic = false)
            advanceTimeBy(100)
            assertFalse(controller.state.value.active)
            controller.shift(80_000, everywhere = true)
            position = 90_500
            advanceTimeBy(100)
            assertTrue(controller.state.value.active)
            assertEquals(listOf("مرحبا"), shown)
            position = 50_000
            advanceTimeBy(100)
            assertEquals(emptyList<String>(), shown)
            controller.reset()
            advanceTimeBy(100)
            assertFalse(controller.state.value.active)
            assertEquals(1, restored)
        }

    @Test
    fun `automatic sync runs once per file and is saved`() =
        runTest {
            val timing = SubtitleTiming(listOf(TimingPoint(0, 2_000), TimingPoint(600_000, -3_000)), automatic = true)
            coEvery { service.analyse(any(), any(), any(), any(), any(), any(), any()) } returns SyncResult.Found(timing)
            val first = controller()
            first.onTrack(track, automatic = true)
            advanceTimeBy(10_000)
            assertEquals(SubtitleSyncStatus.SYNCED, first.state.value.status)
            assertEquals(timing, first.state.value.timing)
            val second = controller()
            second.onTrack(track, automatic = true)
            advanceTimeBy(10_000)
            assertEquals(timing, second.state.value.timing)
            coVerify(exactly = 1) { service.analyse(any(), any(), any(), any(), any(), any(), any()) }
        }

    @Test
    fun `subtitles that do not match stay as they are`() =
        runTest {
            coEvery { service.analyse(any(), any(), any(), any(), any(), any(), any()) } returns SyncResult.NoMatch
            val controller = controller()
            controller.onTrack(track, automatic = true)
            advanceTimeBy(10_000)
            assertEquals(SubtitleSyncStatus.NO_MATCH, controller.state.value.status)
            assertFalse(controller.state.value.active)
            assertTrue(controller.state.value.timing.isZero)
        }

    @Test
    fun `embedded subtitles are not touched by themselves`() =
        runTest {
            val controller = controller()
            controller.onTrack(track.copy(external = false), automatic = true)
            advanceTimeBy(10_000)
            coVerify(exactly = 0) { service.subtitle(any(), any(), any()) }
            verify(exactly = 0) { service.save(any(), any()) }
        }

    @Test
    fun `timing from the sound shows while the server still reads the video and is not saved`() =
        runTest {
            val early = SubtitleTiming(listOf(TimingPoint(0, 700)), automatic = true)
            val final = SubtitleTiming(listOf(TimingPoint(0, 300), TimingPoint(300_000, 300), TimingPoint(300_001, 1_200)), automatic = true)
            coEvery { service.analyse(any(), any(), any(), any(), listOf(2), any(), any()) } coAnswers {
                arg<(SubtitleTiming) -> Unit>(5)(early)
                delay(60_000)
                SyncResult.Found(final)
            }
            val controller = controller()
            controller.onTrack(track.copy(references = listOf(2)), automatic = true)
            advanceTimeBy(10_000)
            assertEquals(early, controller.state.value.timing)
            assertTrue(controller.state.value.active)
            assertTrue(saved.isEmpty())
            advanceTimeBy(60_000)
            assertEquals(final, controller.state.value.timing)
            assertEquals(listOf(final), saved.values.toList())
        }

    @Test
    fun `reference subtitles are inside the video, hold all dialogue, English first`() {
        fun subtitle(
            index: Int,
            language: String,
            title: String? = null,
            external: Boolean = false,
            forced: Boolean = false,
            text: Boolean = true,
        ) = mockk<MediaStream> {
            every { type } returns MediaStreamType.SUBTITLE
            every { this@mockk.index } returns index
            every { this@mockk.language } returns language
            every { this@mockk.title } returns title
            every { isExternal } returns external
            every { isForced } returns forced
            every { isTextSubtitleStream } returns text
        }
        val streams =
            listOf(
                subtitle(0, "ara", external = true),
                subtitle(3, "ger"),
                subtitle(4, "eng", title = "Signs & Songs"),
                subtitle(5, "eng", forced = true),
                subtitle(6, "eng", text = false),
                subtitle(7, "eng"),
                subtitle(8, "fre"),
            )
        assertEquals(listOf(7, 3), referenceSubtitles(streams))
    }
}
