package com.github.damontecres.wholphin.lab

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasRequestFocusAction
import androidx.compose.ui.test.performSemanticsAction
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.api.seerr.model.Season
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.RequestStatus
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.services.DeleteAccess
import com.github.damontecres.wholphin.services.StreamChoiceReason
import com.github.damontecres.wholphin.services.StreamChoiceResult
import com.github.damontecres.wholphin.services.audio
import com.github.damontecres.wholphin.ui.components.ConfirmDeleteContent
import com.github.damontecres.wholphin.ui.components.DeleteBlockedContent
import com.github.damontecres.wholphin.ui.components.DeleteButton
import com.github.damontecres.wholphin.ui.components.ExpandableFaButton
import com.github.damontecres.wholphin.ui.components.LocalButtonLabels
import com.github.damontecres.wholphin.ui.detail.discover.RequestSeason
import com.github.damontecres.wholphin.ui.detail.series.EpisodeList
import com.github.damontecres.wholphin.ui.lab.LabIcons
import com.github.damontecres.wholphin.ui.lab.LabNavItem
import com.github.damontecres.wholphin.ui.lab.LabOfflineContent
import com.github.damontecres.wholphin.ui.lab.LabPowerPhase
import com.github.damontecres.wholphin.ui.lab.LabSeasonEpisodes
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopupContent
import com.github.damontecres.wholphin.ui.components.ExpandablePlayButtons
import com.github.damontecres.wholphin.ui.components.SearchEditTextBox
import com.github.damontecres.wholphin.ui.lab.LabBackToTop
import com.github.damontecres.wholphin.ui.lab.LabButton
import com.github.damontecres.wholphin.ui.lab.LabDiscoverSearch
import com.github.damontecres.wholphin.ui.lab.LabDiscoverSearchResults
import com.github.damontecres.wholphin.ui.lab.LabNameResults
import com.github.damontecres.wholphin.ui.lab.LabPersonResult
import com.github.damontecres.wholphin.ui.lab.LabSearchField
import com.github.damontecres.wholphin.ui.lab.LabSleepDialogContent
import com.github.damontecres.wholphin.ui.lab.LabStudio
import com.github.damontecres.wholphin.ui.lab.LabStudioResult
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.lab.LocalAudioLanguage
import com.github.damontecres.wholphin.ui.lab.labAudioButton
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.playback.overlay.RightPlaybackButtons
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.ui.lab.LabChip
import com.github.damontecres.wholphin.ui.lab.LabChipRow
import com.github.damontecres.wholphin.ui.lab.LabColors
import com.github.damontecres.wholphin.ui.lab.LabDiscoverFilters
import com.github.damontecres.wholphin.ui.lab.LabDiscoverQuery
import com.github.damontecres.wholphin.ui.lab.LabGenre
import com.github.damontecres.wholphin.ui.lab.LabHero
import com.github.damontecres.wholphin.ui.lab.LabLibraryRowState
import com.github.damontecres.wholphin.ui.lab.LabLibraryRows
import com.github.damontecres.wholphin.ui.lab.LabMenuOption
import com.github.damontecres.wholphin.ui.lab.LabMenuOptions
import com.github.damontecres.wholphin.ui.lab.LabRail
import com.github.damontecres.wholphin.ui.lab.LabResultCount
import com.github.damontecres.wholphin.ui.lab.LabWhere
import com.github.damontecres.wholphin.services.subsync.SubtitleTiming
import com.github.damontecres.wholphin.services.subsync.TimingPoint
import com.github.damontecres.wholphin.ui.playback.SubtitleSyncStatus
import com.github.damontecres.wholphin.ui.playback.SubtitleTimingPanel
import com.github.damontecres.wholphin.ui.playback.SubtitleTimingState
import com.github.damontecres.wholphin.ui.preferences.ComposablePreference
import com.github.damontecres.wholphin.ui.preferences.SettingHelp
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import io.mockk.every
import io.mockk.mockk
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.time.Duration.Companion.minutes

/**
 * Renders Sahra screens to PNG files under app/build/lab-screens so the design
 * can be compared with the prototype without a TV. 960x540dp at xhdpi matches
 * a 1080p Android TV.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class LabScreenshots {
    @get:Rule
    val rule = createComposeRule()

    private val focus = FocusRequester()

    private fun show(
        page: String?,
        railOpen: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        rule.setContent {
            WholphinTheme(appThemeColors = AppThemeColors.LAB) {
                Box(Modifier.size(960.dp, 540.dp).background(LabColors.Background)) {
                    val contentFocus = FocusRequester()
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(start = if (page != null) 76.dp else 48.dp, end = 16.dp)
                            .focusRequester(contentFocus)
                            .focusRestorer(),
                    ) { content() }
                    if (page != null) {
                        LabRail(
                            items = LabSamples.nav(page),
                            profileName = "TV",
                            onProfileClick = {},
                            contentFocus = contentFocus,
                            forceOpen = railOpen,
                            bottomItems = listOf(LabNavItem("sleep", "Sleep PC", LabIcons.Sleep, false) {}),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun save(
        name: String,
        focused: Boolean = true,
    ) {
        if (focused) rule.runOnIdle { focus.requestFocus() }
        rule.waitForIdle()
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/lab-screens").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    private fun HomeTop() {
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.padding(start = 8.dp, top = 52.dp).width(460.dp),
        ) {
            LabHero(LabSamples.hero)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LabButton("View title", {}, Modifier.focusRequester(focus))
                LabButton("In Watch later", {}, active = true)
                LabButton("Another pick", {})
            }
        }
        Box(Modifier.padding(top = 360.dp)) { LabSamples.Cards("Continue watching", LabSamples.watching, wide = true) }
    }

    @Test
    fun home() {
        show("Home") { HomeTop() }
        save("01-home")
    }

    @Test
    fun railOpen() {
        show("Home", railOpen = true) { HomeTop() }
        save("02-rail-open")
    }

    @Test
    fun rows() {
        show("Home") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 16.dp)) {
                LabSamples.Cards("For you", LabSamples.posters, firstModifier = Modifier.focusRequester(focus))
                LabSamples.Cards("Top rated films", LabSamples.posters.take(5), ranked = true)
            }
        }
        save("03-rows")
    }

    @Test
    fun discover() {
        show("Discover") {
            val query = LabDiscoverQuery(genres = setOf(LabGenre.entries[0], LabGenre.entries[1]), minRating = 6)
            Column {
                LabSearchField("", {}, {}, Modifier.padding(start = 8.dp, top = 18.dp))
                LabDiscoverFilters(
                    query = query,
                    defaultQuery = LabDiscoverQuery(minRating = 6),
                    services = listOf(LabWhere.AppleTv, LabWhere.Osn),
                    onChange = {},
                    onReset = {},
                    modifier = Modifier.padding(start = 8.dp, top = 12.dp),
                )
                LabResultCount("1,240 titles since 1990", Modifier.padding(start = 8.dp, top = 10.dp))
                LabSamples.Cards("", LabSamples.posters, firstModifier = Modifier.focusRequester(focus))
            }
        }
        save("04-discover")
    }

    @Test
    fun genreMenu() {
        show("Discover") {
            Box(
                Modifier
                    .padding(start = 60.dp, top = 60.dp)
                    .background(LabColors.Surface3, RoundedCornerShape(16.dp))
                    .padding(vertical = 8.dp),
            ) {
                LabMenuOptions(
                    options = LabGenre.entries.mapIndexed { i, genre -> LabMenuOption(genre.label, i in 1..2) {} },
                    columns = 3,
                    columnWidth = 150.dp,
                    onPicked = {},
                )
            }
        }
        save("05-genre-menu", focused = false)
    }

    @Test
    fun pcOffline() {
        show(null) { LabOfflineContent(false, LabPowerPhase.IDLE, {}, {}, Modifier.fillMaxSize(), focus) }
        rule.onNodeWithText("Wake PC").assertIsFocused()
        save("16-pc-offline", focused = false)
    }

    @Test
    fun pcWakeFailed() {
        show(null) { LabOfflineContent(false, LabPowerPhase.WAKE_FAILED, {}, {}, Modifier.fillMaxSize(), focus) }
        save("17-pc-wake-failed", focused = false)
    }

    /** The second OK press puts the PC to sleep: the confirm button has the focus. */
    @Test
    fun pcSleepConfirm() {
        var confirmed = 0
        show(null) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                LabSleepDialogContent({ confirmed++ }, {}, Modifier.background(LabColors.Surface2))
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("Sleep now").assertIsFocused()
        save("18-pc-sleep-confirm", focused = false)
        rule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        org.junit.Assert.assertEquals(1, confirmed)
    }

    @Test
    fun title() {
        show(null) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 48.dp)) {
                LabHero(LabSamples.film, Modifier.padding(start = 8.dp), overviewLines = 0)
                ExpandablePlayButtons(
                    title = "The Green Mile",
                    resumePosition = 10.minutes,
                    watched = false,
                    favorite = true,
                    deleteAccess = DeleteAccess.ALLOWED,
                    trailers = listOf(),
                    playOnClick = {},
                    watchOnClick = {},
                    favoriteOnClick = {},
                    moreOnClick = {},
                    trailerOnClick = {},
                    onConfirmDelete = {},
                    chooseVersionParams = null,
                    buttonOnFocusChanged = {},
                    modifier = Modifier.focusRequester(focus),
                    afterPlay = { LabButton("Watch later", {}, it) },
                    audioButton =
                        labAudioButton(
                            ChosenStreams(
                                itemPlayback = null,
                                audioStc = emptyList(),
                                subtitleStc = emptyList(),
                                itemId = UUID.randomUUID(),
                                source = mockk { every { mediaStreams } returns listOf(audio(1, "jpn"), audio(2, "eng")) },
                                videoStream = null,
                                audioStream = StreamChoiceResult(audio(1, "jpn"), StreamChoiceReason.Unknown),
                                subtitleStream = StreamChoiceResult(null, StreamChoiceReason.Unknown),
                                subtitlesDisabled = false,
                            ),
                            onChoose = {},
                        ),
                )
                LabSamples.Cards("More like this", LabSamples.posters)
            }
        }
        save("06-title")
    }

    @Test
    fun sideSheet() {
        show(null) {
            Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.fillMaxSize()) {
                DialogPopupContent(
                    title = "The Green Mile",
                    dialogItems =
                        listOf("Go to", "Play from start", "Mark watched", "Add to favorites", "Choose subtitles")
                            .map { DialogItem(text = it, onClick = {}) },
                    waiting = false,
                    onDismissRequest = {},
                    modifier =
                        Modifier
                            .focusRequester(focus)
                            .width(310.dp)
                            .fillMaxHeight()
                            .background(LabColors.Surface2)
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                )
            }
        }
        save("07-side-sheet")
    }

    @Test
    fun search() {
        show("Search") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 24.dp)) {
                SearchEditTextBox(
                    value = "green",
                    onValueChange = {},
                    onSearchClick = {},
                    readOnly = true,
                    height = 46.dp,
                    modifier = Modifier.padding(start = 8.dp).width(460.dp).focusRequester(focus),
                )
                LabChipRow(Modifier.padding(start = 8.dp)) {
                    items(listOf("Discover", "Library")) { LabChip(it, {}, active = it == "Discover") }
                }
                LabSamples.Cards("Results", LabSamples.posters)
            }
        }
        save("08-search")
    }

    private fun title(
        name: String,
        rating: Double,
        type: SeerrItemType = SeerrItemType.MOVIE,
    ) = DiscoverItem(name.hashCode(), type, name, null, null, SeerrAvailability.UNKNOWN, null, null, null, null, null, voteAverage = rating, voteCount = 5000)

    /** The real results under the real field: focus goes to the first film, Back leaves. */
    private fun searchResults(
        text: String,
        results: LabNameResults,
        first: String,
        file: String,
    ): List<Destination> {
        val opened = mutableListOf<Destination>()
        var left = false
        show("Discover") {
            Column {
                LabSearchField(text, {}, {}, Modifier.padding(start = 8.dp, top = 18.dp))
                LabDiscoverSearchResults(
                    search = LabDiscoverSearch(text, DataLoadingState.Success(results)),
                    takeFocus = true,
                    onFocusTaken = {},
                    onNavigate = { opened += it },
                    onLeave = { left = true },
                )
            }
        }
        rule.mainClock.advanceTimeBy(1_500)
        rule.waitForIdle()
        rule.onNode(isFocused() and hasAnySibling(hasText(first))).assertExists()
        save(file, focused = false)
        assertTrue(LabBackToTop.handle())
        assertTrue(left)
        return opened
    }

    @Test
    fun searchPerson() {
        val films = listOf("Pulp Fiction" to 8.5, "Django Unchained" to 8.2, "Inglourious Basterds" to 8.2, "Reservoir Dogs" to 8.1, "Kill Bill: Vol. 1" to 8.0, "The Hateful Eight" to 7.7, "Jackie Brown" to 7.4, "Death Proof" to 6.8)
        val acted = listOf("From Dusk Till Dawn" to 7.1, "Desperado" to 6.9, "Four Rooms" to 6.1)
        val person = DiscoverItem(138, SeerrItemType.PERSON, "Quentin Tarantino", null, null, SeerrAvailability.UNKNOWN, null, null, null, null, null)
        val opened =
            searchResults(
                "tarantino",
                LabNameResults(
                    titles = emptyList(),
                    person = LabPersonResult(person, "Director", listOf("Directed" to films.map { title(it.first, it.second) }, "Acted in" to acted.map { title(it.first, it.second) })),
                    namesFirst = true,
                ),
                "Pulp Fiction",
                "13-search-person",
            )
        // Down to the next row, up twice to the button next to the name
        rule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        rule.onNode(isFocused() and hasAnySibling(hasText("From Dusk Till Dawn"))).assertExists()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionUp) }
        rule.waitForIdle()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionUp) }
        rule.waitForIdle()
        rule.onNodeWithText("See all").assertIsFocused()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        assertEquals(listOf<Destination>(Destination.DiscoveredItem(person)), opened)
    }

    @Test
    fun searchStudio() {
        val studio = LabStudio("Disney", listOf(2), 2739)
        searchResults(
            "disney",
            LabNameResults(
                titles = emptyList(),
                studio = LabStudioResult(studio, listOf(title("Moana", 7.6), title("Zootopia", 7.7)), listOf(title("The Mandalorian", 8.4, SeerrItemType.TV))),
                namesFirst = true,
                studioFirst = true,
            ),
            "Moana",
            "14-search-studio",
        )
    }

    /** The real Library page: a row for each library, unrated titles included. */
    @Test
    fun library() {
        val movies =
            listOf("My own video" to null, "The Green Mile" to 8.6f, "Interstellar" to 8.7f, "Low rated film" to 4.2f, "Dune" to 8.0f, "Heat" to 8.3f, "Severance" to 7.9f)
        val rows =
            listOf(
                LabLibraryRowState(UUID.randomUUID(), "Movies", movies.map { (name, rating) -> libraryItem(name, rating, BaseItemKind.MOVIE) }),
                LabLibraryRowState(UUID.randomUUID(), "Shows", listOf(libraryItem("Severance", 8.7f, BaseItemKind.SERIES), libraryItem("Dark", 8.7f, BaseItemKind.SERIES))),
                LabLibraryRowState(UUID.randomUUID(), "Anime", listOf(libraryItem("Hunter x Hunter", null, BaseItemKind.SERIES))),
            )
        val images = mockk<ImageUrlService>(relaxed = true)
        every { images.getItemImageUrl(any<BaseItem>(), any(), any(), any(), any()) } returns null
        show("Library") {
            CompositionLocalProvider(LocalImageUrlService provides images) {
                Column {
                    LabChipRow(modifier = Modifier.padding(start = 8.dp, top = 16.dp)) {
                        items(listOf("All", "Movies", "Shows", "Anime")) { LabChip(it, {}, active = it == "All") }
                    }
                    LabLibraryRows(rows = rows, onClickItem = {}, onLongClickItem = { _, _ -> })
                }
            }
        }
        // The page takes focus by itself once its rows are laid out
        rule.mainClock.advanceTimeBy(1_500)
        rule.waitForIdle()
        rule.onNode(isFocused() and hasAnySibling(hasText("My own video"))).assertExists()
        rule.onNodeWithText("Movies  ·  7").assertExists()
        rule.onNodeWithText("Shows  ·  2").assertExists()
        rule.onNodeWithText("My own video").assertExists()
        save("09-library", focused = false)
        rule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        rule.onNode(isFocused() and hasAnySibling(hasText("Hunter x Hunter"))).assertExists()
        save("10-library-anime", focused = false)
    }

    @Test
    fun settingHelp() {
        show(null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SettingHelp(AppPreference.HideLowRated, Modifier.weight(.6f))
                Column(Modifier.weight(.4f).fillMaxHeight().background(LabColors.Surface1).padding(16.dp)) {
                    listOf(AppPreference.HideLowRated, AppPreference.HideOld, AppPreference.PreferImax, AppPreference.SmartDownmix).forEachIndexed { index, setting ->
                        ComposablePreference(
                            preference = setting,
                            value = true,
                            onValueChange = {},
                            onNavigate = {},
                            modifier = if (index == 0) Modifier.focusRequester(focus) else Modifier,
                        )
                    }
                }
            }
        }
        save("11-setting-help")
    }

    /** The player's right-hand buttons: the sound one says which language is playing */
    @Test
    fun playerAudioButton() {
        show(null) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.BottomEnd) {
                CompositionLocalProvider(LocalAudioLanguage provides "Japanese") {
                    RightPlaybackButtons(
                        onControllerInteraction = {},
                        onClickPlaybackDialogType = {},
                        modifier = Modifier.focusRequester(focus),
                    )
                }
            }
        }
        save("15-player-audio")
    }

    @Test
    fun subtitleTiming() {
        show(null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                SubtitleTimingPanel(
                    state =
                        SubtitleTimingState(
                            available = true,
                            timing = SubtitleTiming(listOf(TimingPoint(0, 2_230), TimingPoint(6_000_000, -4_080))),
                            status = SubtitleSyncStatus.SYNCED,
                        ),
                    positionMs = { 600_000 },
                    onShift = { _, _ -> },
                    onSync = {},
                    onReset = {},
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
        save("12-subtitle-timing", focused = false)
    }

    /** A series with one season in the library: the others are beside it, ready to request. */
    @Test
    fun missingSeasons() {
        val images = mockk<ImageUrlService>(relaxed = true)
        every { images.getItemImageUrl(any<BaseItem>(), any(), any(), any(), any()) } returns null
        val first = BaseItem(BaseItemDto(id = UUID.randomUUID(), name = "Season 1", type = BaseItemKind.SEASON, indexNumber = 1))

        fun missing(
            number: Int,
            availability: SeerrAvailability,
        ) = RequestSeason(Season(seasonNumber = number, name = "Season $number"), RequestStatus.UNKNOWN, availability, availability == SeerrAvailability.UNKNOWN)
        var pressed: Int? = null
        show(null) {
            CompositionLocalProvider(LocalImageUrlService provides images, LocalButtonLabels provides true) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 48.dp)) {
                    LabHero(LabSamples.hero, Modifier.padding(start = 8.dp), overviewLines = 0)
                    ExpandableFaButton(R.string.lab_request_seasons, R.string.fa_download, {}, Modifier.padding(start = 8.dp).focusRequester(focus))
                    LabSeasonEpisodes(
                        seasons = listOf(first),
                        seasonIndex = 0,
                        episodes = EpisodeList.Loading,
                        onChangeSeason = {},
                        onOpenSeason = { _, _ -> },
                        onLongClickSeason = { _, _ -> },
                        onClickEpisode = {},
                        onLongClickEpisode = { _, _ -> },
                        missingSeasons = listOf(missing(2, SeerrAvailability.PROCESSING), missing(3, SeerrAvailability.UNKNOWN), missing(4, SeerrAvailability.UNKNOWN)),
                        onClickMissing = { pressed = it.season.seasonNumber },
                    )
                }
            }
        }
        rule.onNodeWithText("Season 2 · Requested").assertExists()
        save("13-missing-seasons")
        // A remote has no touch: focus the button, then press OK
        rule
            .onNode(hasRequestFocusAction() and (hasText("Season 3") or hasAnyDescendant(hasText("Season 3"))), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.RequestFocus)
        rule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.runOnIdle { assertEquals(3, pressed) }
    }

    private fun libraryItem(
        name: String,
        rating: Float?,
        type: BaseItemKind,
    ) = BaseItem(BaseItemDto(id = UUID.randomUUID(), name = name, type = type, communityRating = rating, productionYear = 2014))

    /** Left from the page opens the rail on the current page; Right returns to where you were. */
    @Test
    fun deleteConfirmation() {
        show(null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ConfirmDeleteContent("The Green Mile", BaseItemKind.MOVIE, onCancel = {}, onConfirm = {}, cancelFocus = focus)
            }
        }
        save("16-delete-confirm")
    }

    @Test
    fun deleteBlocked() {
        show(null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { DeleteBlockedContent({}, okFocus = focus) }
        }
        save("17-delete-blocked")
    }

    /** Delete never runs from the button itself, only from the confirmation, which opens on Cancel */
    @Test
    fun deleteAsksFirst() {
        var deleted = 0
        val access = mutableStateOf(DeleteAccess.ALLOWED)
        show(null) {
            // As on the title pages, where every button shows its name
            CompositionLocalProvider(LocalButtonLabels provides true) {
                DeleteButton(title = "Film", access = access.value, onConfirmDelete = { deleted++ })
            }
        }

        rule.onNodeWithText("Delete").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Cancel").assertIsFocused()
        assertEquals(0, deleted)
        rule.onNodeWithText("Cancel").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Cancel").assertDoesNotExist()
        assertEquals(0, deleted)

        rule.onNodeWithText("Delete").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(1, deleted)

        // No permission on the server: explains, and there is nothing to confirm
        access.value = DeleteAccess.BLOCKED
        rule.waitForIdle()
        rule.onNodeWithText("Delete").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Cancel").assertDoesNotExist()
        rule.onNodeWithText("Allow media deletion from", substring = true).assertExists()
        assertEquals(1, deleted)
    }

    @Test
    fun railNavigation() {
        show("Discover") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 200.dp)) {
                LabButton("First", {}, Modifier.testTag("first").focusRequester(focus))
                LabButton("Second", {}, Modifier.testTag("second"))
            }
        }
        rule.runOnIdle { focus.requestFocus() }
        rule.onNodeWithTag("first").assertIsFocused()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
        rule.waitForIdle()
        rule.onNodeWithText("Discover").assertIsFocused()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        rule.onNodeWithTag("first").assertIsFocused()
    }
}
