package com.github.damontecres.wholphin.lab

import com.github.damontecres.wholphin.data.SeriesTrackChoiceDao
import com.github.damontecres.wholphin.data.model.JellyfinUserPreferences
import com.github.damontecres.wholphin.data.model.SeriesTrackChoice
import com.github.damontecres.wholphin.data.model.SeriesTrackChoiceType
import com.github.damontecres.wholphin.data.model.TrackChoiceParentType
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.ORIGINAL_LANGUAGE
import com.github.damontecres.wholphin.services.OriginalAudio
import com.github.damontecres.wholphin.services.StreamChoiceService
import com.github.damontecres.wholphin.services.audio
import com.github.damontecres.wholphin.services.mockServerRepo
import com.github.damontecres.wholphin.services.normalizeLanguage
import com.github.damontecres.wholphin.services.originalAudioIndexes
import com.github.damontecres.wholphin.services.originalLanguage
import io.mockk.mockk
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.MediaStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Track lists are the ones in the user's own files, with the codes Jellyfin 12 reports. */
class LabOriginalAudioTest {
    private val service = StreamChoiceService(mockServerRepo(ORIGINAL_LANGUAGE, null, null), mockk<SeriesTrackChoiceDao>(), mockk())

    private fun pick(
        tracks: List<MediaStream>,
        original: OriginalAudio?,
        stc: List<SeriesTrackChoice> = emptyList(),
    ) = service
        .chooseAudioStream(tracks, null, stc, UserPreferences(AppPreferences.getDefaultInstance(), JellyfinUserPreferences()), original)
        .stream
        ?.index

    private val bebop =
        listOf(
            audio(1, "jpn", true).copy(channels = 6),
            audio(2, "jpn", true).copy(channels = 2),
            audio(3, "eng", true).copy(channels = 6),
            audio(4, "eng", true).copy(channels = 2),
            audio(5, "deu", true).copy(channels = 6),
            audio(6, "deu", true).copy(channels = 2),
        )

    @Test
    fun originalLanguagePlays() {
        assertEquals(1, pick(bebop, OriginalAudio("jpn", setOf(1, 2))))
        // Episode 5 flags only the stereo mix as original: still the same 5.1 as the other episodes
        assertEquals(1, pick(bebop, OriginalAudio("jpn", setOf(2))))
        // Bullet Train, The Mask: the dub is the default track
        assertEquals(2, pick(listOf(audio(1, "rus", true), audio(2, "eng")), OriginalAudio("eng")))
        // InuYasha: the file says "fre" or "fra"
        assertEquals(1, pick(listOf(audio(1, "jpn"), audio(2, "fra", true)), OriginalAudio("jpn")))
        assertEquals(2, pick(listOf(audio(1, "eng", true), audio(2, "fre")), OriginalAudio("fra")))
    }

    @Test
    fun withoutTheOriginalTheFileDefaultPlays() {
        // Never again the first language of the alphabet
        assertEquals(1, pick(bebop, OriginalAudio()))
        assertEquals(1, pick(bebop, null))
        assertEquals(2, pick(listOf(audio(1, "deu"), audio(2, "rus", true)), OriginalAudio("jpn")))
        assertEquals(1, pick(listOf(audio(1, "rus"), audio(2, "deu")), OriginalAudio("jpn")))
        // Language unknown, but the file marks its original track
        assertEquals(2, pick(listOf(audio(1, "rus", true), audio(2, "eng")), OriginalAudio(null, setOf(2))))
        assertNull(pick(emptyList(), OriginalAudio("jpn")))
    }

    @Test
    fun commentaryIsLast() {
        val commentary = audio(1, "jpn", title = "Commentary").copy(channels = 6)
        assertEquals(2, pick(listOf(commentary, audio(2, "jpn")), OriginalAudio("jpn")))
        assertEquals(1, pick(listOf(commentary), OriginalAudio("jpn")))
    }

    @Test
    fun hisOwnChoiceWins() {
        val german =
            SeriesTrackChoice(
                userId = 1,
                parentId = UUID.randomUUID(),
                parentType = TrackChoiceParentType.SERIES,
                type = SeriesTrackChoiceType.AUDIO,
                language = "deu",
            )
        assertEquals(5, pick(bebop, OriginalAudio("jpn"), listOf(german)))
    }

    @Test
    fun languageCodes() {
        listOf("ja", "jpn", "JPN", "ja-JP").forEach { assertEquals("jpn", normalizeLanguage(it)) }
        listOf("de", "ger", "deu").forEach { assertEquals("deu", normalizeLanguage(it)) }
        listOf("zh", "chi", "cn", "zh-TW").forEach { assertEquals("zho", normalizeLanguage(it)) }
        listOf("nb", "no", "nor").forEach { assertEquals("nor", normalizeLanguage(it)) }
        listOf(null, "", "und", "xx", "Japanese").forEach { assertNull(normalizeLanguage(it)) }
    }

    @Test
    fun serverAnswer() {
        val json =
            Json.parseToJsonElement(
                """{"OriginalLanguage":"ja","MediaSources":[{"Id":"a","MediaStreams":[
                {"Index":0,"Type":"Video","IsOriginal":true},{"Index":1,"Type":"Audio","IsOriginal":true},
                {"Index":2,"Type":"Audio","IsOriginal":false},{"Index":3,"Type":"Audio"}]},{"Id":"b","MediaStreams":[]}]}""",
            ) as JsonObject
        assertEquals("jpn", json.originalLanguage())
        assertEquals(setOf(1), json.originalAudioIndexes("a"))
        assertEquals(emptySet<Int>(), json.originalAudioIndexes("b"))
        val empty = Json.parseToJsonElement("""{"OriginalLanguage":null}""") as JsonObject
        assertNull(empty.originalLanguage())
        assertEquals(emptySet<Int>(), empty.originalAudioIndexes("a"))
    }
}
