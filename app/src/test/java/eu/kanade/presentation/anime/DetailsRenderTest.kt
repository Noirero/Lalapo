package eu.kanade.presentation.anime

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import aniyomi.domain.anime.model.SeasonAnime
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.Options
import coil3.request.SuccessResult
import eu.kanade.domain.ui.ThemeKeys
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.anime.components.AnimeToolbar
import eu.kanade.presentation.anime.components.ExpandableAnimeDescription
import eu.kanade.presentation.more.settings.widget.DetailsLayoutPicker
import eu.kanade.presentation.theme.PaletteSelection
import eu.kanade.presentation.theme.componentColors
import eu.kanade.presentation.theme.palette.PalettePreset
import eu.kanade.presentation.theme.palette.PaletteSource
import eu.kanade.presentation.theme.palette.contrastOn
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.coil.useBackground
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.ui.anime.AnimeSeasonItem
import eu.kanade.tachiyomi.ui.anime.AnimeViewModel
import eu.kanade.tachiyomi.ui.anime.EpisodeList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.episode.model.Episode
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.model.StubSource
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.TwoPanelBox
import tachiyomi.presentation.core.i18n.stringResource
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "en-rUS-w432dp-h900dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
@OptIn(DelicateCoilApi::class)
class DetailsRenderTest {
    @get:Rule
    val compose = createComposeRule()
    private val anime = Anime.create().copy(
        id = 12,
        source = 21,
        ogTitle = "Solstice",
        ogAuthor = "Studio Sun",
        ogStatus = SAnime.ONGOING.toLong(),
        backgroundUrl = "fixture://artwork",
    )
    private val source = StubSource(21, "en", "Fixture")
    private val broken = anime.copy(id = 33, ogTitle = "No art")
    private val failures = AtomicInteger()
    private lateinit var loader: ImageLoader

    @Before
    fun artwork() {
        val bitmap = Bitmap.createBitmap(80, 110, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.RED)
        val background = Bitmap.createBitmap(160, 80, Bitmap.Config.ARGB_8888)
        background.eraseColor(android.graphics.Color.BLUE)
        loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext<Application>())
            .components {
                add(object : Interceptor {
                    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                        val request = chain.request
                        val backdrop = Options(request.context, extras = request.extras).useBackground
                        if (request.data == broken || (backdrop && (request.data as? Anime)?.backgroundUrl == null)) {
                            failures.incrementAndGet()
                            return ErrorResult(null, chain.request, IllegalArgumentException("Missing image"))
                        }
                        val image = if (backdrop) background else bitmap
                        return SuccessResult(image.asImage(), request, DataSource.MEMORY)
                    }
                })
            }
            .build()
        SingletonImageLoader.setUnsafe(loader)
    }

    @After
    fun release() {
        SingletonImageLoader.reset()
        loader.shutdown()
    }

    @Test
    fun pickerLeavesUpgradesAloneUntilAnExplicitChoice() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = app.getSharedPreferences("details-picker", 0)
        val preferences = UiPreferences(AndroidPreferenceStore(store))
        compose.setContent { DetailsLayoutPicker(preferences) }
        compose.onNodeWithText("Previous layout").assertIsSelected()
        assertTrue(!preferences.detailsLayout.isSet())
        for ((label, key) in listOf(
            "Compact" to ThemeKeys.COMPACT,
            "Expressive" to ThemeKeys.EXPRESSIVE,
            "Previous layout" to ThemeKeys.PREVIOUS,
        )) {
            compose.onNodeWithText(label).assertHeightIsAtLeast(48.dp).performClick()
            compose.onNodeWithText(label).assertIsSelected()
            assertEquals(key, preferences.detailsLayout.get())
            assertEquals(key, UiPreferences(AndroidPreferenceStore(store)).detailsLayout.get())
        }
    }

    @Test
    fun bothLayoutsUseTheSameArtworkActionsProgressAndSynopsis() {
        var layout by mutableStateOf(ThemeKeys.COMPACT)
        var dark by mutableStateOf(false)
        var ink = Color.Unspecified
        var chip = Color.Unspecified
        var accent = Color.Unspecified
        val next = Episode.create().copy(id = 9, name = "Night", lastSecondSeen = 3000)
        val taps = mutableListOf<String>()
        var library = ""
        var share = ""
        var download = ""
        var tracker = ""
        compose.setContent {
            val scheme = PaletteSelection(PalettePreset.CUSTOM, PaletteSource.MONOCHROME, "#FF0000")
                .resolve(dark, false, null).scheme.componentColors()
            MaterialTheme(colorScheme = scheme) {
                ink = scheme.onSurface
                chip = scheme.secondaryContainer
                accent = scheme.primary
                library = stringResource(MR.strings.add_to_library)
                share = stringResource(MR.strings.action_share)
                download = stringResource(MR.strings.action_download)
                tracker = stringResource(MR.strings.manga_tracking_tab)
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val title = if (dark) anime.copy(backgroundUrl = null) else anime
                    DetailsHero(title, source.name, layout, 0.dp, { taps += "cover" }) { _, _ -> }
                    DetailsActions(
                        favorite = false,
                        type = FetchType.Episodes,
                        next = next,
                        started = true,
                        total = 12,
                        trackingCount = 0,
                        syncing = false,
                        onLibrary = { taps += "library" },
                        onWatch = { taps += "watch" },
                        onTracker = { taps += "tracker" },
                        onDownload = {},
                        onShare = { taps += "share" },
                    )
                    DetailsProgress(8, 12, next)
                    ExpandableAnimeDescription(
                        false, "Two suns", { listOf("Fantasy") }, "", {}, {}, {}, emptyList(), {}, {},
                        LibraryDisplayMode.List, concise = true,
                    )
                }
            }
        }
        for (night in listOf(false, true)) {
            var previousWidth = 0
            for (choice in listOf(ThemeKeys.COMPACT, ThemeKeys.EXPRESSIVE)) {
                compose.runOnIdle {
                    dark = night
                    layout = choice
                }
                compose.waitForIdle()
                for (label in listOf(
                    "Solstice",
                    "Studio Sun",
                    "Source: Fixture",
                    "Two suns",
                    "Fantasy",
                    "Up next: Night",
                    "Watch progress",
                    "8 / 12 episodes",
                    download,
                )) {
                    compose.onNodeWithText(label).assertExists()
                }
                val cover = compose.onNodeWithContentDescription("Open anime artwork")
                compose.onNodeWithText("More").assertDoesNotExist()
                fun bounds(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
                val sourceChip = bounds("Source: Fixture")
                val status = bounds("Ongoing")
                assertTrue(sourceChip.right <= status.left)
                assertEquals(sourceChip.center.y, status.center.y, 2f)
                assertEquals(bounds(tracker).center.y, bounds(download).center.y, 2f)
                assertEquals(bounds(share).center.y, bounds(download).center.y, 2f)
                assertTrue(bounds("Watch progress").right <= bounds("8 / 12 episodes").left)
                compose.waitUntil(5000) {
                    val image = cover.captureToImage().toPixelMap()
                    image[image.width / 2, image.height / 2] == Color.Red
                }
                val title = bounds("Solstice")
                val y = title.top.toInt() + 2
                compose.waitUntil(5000) {
                    val pixel = compose.onRoot().captureToImage().toPixelMap()[2, y]
                    if (night) pixel.red > pixel.blue + 0.1f else pixel.blue > pixel.red + 0.1f
                }
                val pixels = compose.onRoot().captureToImage().toPixelMap()
                assertEquals(pixels[2, y], pixels[title.center.x.toInt(), y])
                assertTrue(ink.contrastOn(pixels[2, y]) >= 4.5f)
                val bar = bounds("Watch progress").bottom.toInt() until bounds("Up next: Night").top.toInt()
                assertTrue(
                    bar.count { row ->
                        pixels[pixels.width / 2, row] == accent && pixels[pixels.width * 4 / 5, row] != accent
                    } >= 8,
                )
                val genre = compose.onNodeWithText("Fantasy").assertHeightIsAtLeast(48.dp).captureToImage().toPixelMap()
                assertEquals(chip, genre[genre.width / 2, genre.height / 2 - 18])
                val width = cover.fetchSemanticsNode().size.width
                assertTrue(width > previousWidth)
                previousWidth = width
                cover.performClick()
                for (label in listOf(library, "Continue watching", tracker, share)) {
                    compose.onNodeWithText(label).assertHeightIsAtLeast(48.dp).performClick()
                }
            }
        }
        val expected = listOf("cover", "library", "watch", "tracker", "share")
        assertEquals(List(4) { expected }.flatten(), taps)
    }

    @Test
    fun toolbarKeepsAllFourActionsWithoutDuplicatingCategories() {
        val calls = mutableListOf<String>()
        compose.setContent {
            AnimeToolbar(
                title = "Solstice",
                hasFilters = false,
                navigateUp = {},
                onClickFilter = {},
                onClickShare = null,
                onClickDownload = null,
                onClickEditCategory = { calls += "category" },
                onClickRefresh = {},
                onClickMigrate = null,
                onClickSettings = null,
                onClickSkipIntro = null,
                onClickEditNotes = {},
                onClickEditInfo = null,
                actionModeCounter = 0,
                onCancelActionMode = {},
                onSelectAll = {},
                onInvertSelection = {},
                titleAlphaProvider = { 1f },
                backgroundAlphaProvider = { 1f },
                enhanced = true,
                onWeb = { calls += "web" },
                onCopy = { calls += "copy" },
                onInterval = { calls += "interval" },
            )
        }
        for (label in listOf("Open in WebView", "Copy link", "Set interval", "Edit categories")) {
            compose.onNodeWithContentDescription("More options").performClick()
            compose.onNodeWithText(label).performClick()
        }
        assertEquals(listOf("web", "copy", "interval", "category"), calls)
    }

    @Test
    @Config(qualifiers = "en-rUS-w900dp-h800dp-xhdpi")
    fun tabletKeepsBothPanesAndUsesThemedFallbackForFailedArtwork() {
        val colors = PaletteSelection(PalettePreset.EMERALD, PaletteSource.BLOOD_ECLIPSE, "#DD0000")
            .resolve(true, false, null).scheme.componentColors()
        compose.setContent {
            MaterialTheme(colorScheme = colors) {
                TwoPanelBox(
                    startContent = { DetailsHero(broken, "", ThemeKeys.COMPACT, 0.dp, {}) { _, _ -> } },
                    endContent = { DetailsMessage(DetailsEmpty.Episodes, { true }) {} },
                )
            }
        }
        compose.waitUntil(5000) { failures.get() >= 2 }
        val left = compose.onNodeWithText("No art").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val right = compose.onNodeWithText("No episodes yet").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(left.right <= right.left)
        val cover = compose.onNodeWithContentDescription("Open anime artwork").captureToImage().toPixelMap()
        assertEquals(colors.surfaceVariant, cover[cover.width / 2, cover.height / 2])
        compose.onNodeWithText("Source:", substring = true).assertDoesNotExist()
    }

    @Test
    fun emptyBranchesRefreshAndResetKeepDifferentActions() {
        for (type in FetchType.entries) {
            assertNull(detailsEmpty(type, 3, true, false, false, false))
            assertNull(detailsEmpty(type, 3, false, false, false, true))
            assertEquals(DetailsEmpty.Source, detailsEmpty(type, 3, false, true, false, false))
            assertEquals(DetailsEmpty.Offline, detailsEmpty(type, 0, false, false, true, true))
            assertEquals(DetailsEmpty.Filtered, detailsEmpty(type, 0, false, false, false, true))
            val expected = if (type == FetchType.Seasons) DetailsEmpty.Seasons else DetailsEmpty.Episodes
            assertEquals(expected, detailsEmpty(type, 0, false, false, false, false))
        }
        var empty by mutableStateOf<DetailsEmpty?>(null)
        var resets = 0
        var retries = 0
        var retry = ""
        compose.setContent {
            retry = stringResource(MR.strings.action_retry)
            val value = empty
            if (value == null) {
                DetailsLoading(ThemeKeys.COMPACT)
            } else {
                DetailsMessage(value, {
                    resets++
                    true
                }) { retries++ }
            }
        }
        compose.waitForIdle()
        compose.runOnIdle { empty = DetailsEmpty.Filtered }
        compose.onNodeWithText("Reset filters").performClick()
        compose.runOnIdle { empty = DetailsEmpty.Episodes }
        compose.onNodeWithText("No episodes yet").assertIsDisplayed()
        compose.onNodeWithText(retry).performClick()
        compose.runOnIdle { empty = DetailsEmpty.Seasons }
        compose.onNodeWithText("No seasons yet").assertIsDisplayed()
        compose.onNodeWithText(retry).performClick()
        compose.runOnIdle { empty = DetailsEmpty.Offline }
        compose.onNodeWithText(retry).assertDoesNotExist()
        compose.runOnIdle { empty = DetailsEmpty.Source }
        compose.onNodeWithText("Source unavailable").assertIsDisplayed()
        assertEquals(1, resets)
        assertEquals(2, retries)
    }

    @Test
    fun missingSourceAndOfflineModeAllowOnlyTheMatchingDownload() {
        val available = Episode.create().copy(id = 13)
        val remote = available.copy(id = 14)
        val state = AnimeViewModel.State.Success(
            anime,
            source,
            false,
            listOf(
                EpisodeList.Item(available, Download.State.DOWNLOADED, 100),
                EpisodeList.Item(remote, Download.State.DOWNLOADING, 99),
            ),
            emptyList(),
            emptySet(),
            emptySet(),
        )
        for (offline in listOf(false, true)) {
            val options = DetailsOptions(ThemeKeys.COMPACT, offline, available) { true }
            assertTrue(options.canPlay(state, available))
            assertTrue(!options.canPlay(state, remote))
            assertTrue(!options.canPlay(state, available.copy(id = 15)))
        }
    }

    @Test
    fun networkRetryDoesNotReplaceCachedData() {
        val host = SnackbarHostState()
        var retries = 0
        var retry = ""
        compose.setContent {
            retry = stringResource(MR.strings.action_retry)
            Column {
                DetailsProgress(1, 2, null)
                DetailsSnackbar(host) { retries++ }
            }
            LaunchedEffect(Unit) { host.showSnackbar("Timeout") }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Timeout", substring = true).assertExists()
        compose.onNodeWithText(retry).performClick()
        compose.onNodeWithText("1 / 2 episodes").assertIsDisplayed()
        assertEquals(1, retries)
    }

    @Test
    fun seasonRouteOpensTheSelectedChildInGridAndList() {
        val child = anime.copy(id = 73, ogTitle = "Winter")
        val season = AnimeSeasonItem(SeasonAnime(child, 12, 5, 1, 0, 0, 0, 0))
        var flags by mutableStateOf(0L)
        var layout by mutableStateOf(ThemeKeys.COMPACT)
        val opened = mutableListOf<Long>()
        compose.setContent {
            val parent = anime.copy(fetchType = FetchType.Seasons, seasonFlags = flags)
            Column {
                DetailsHero(parent, source.name, layout, 0.dp, {}) { _, _ -> }
                LazyVerticalGrid(GridCells.Fixed(2)) {
                    sharedSeasons(parent, listOf(season), 900, { opened += it.id }, null)
                }
            }
        }
        for (choice in listOf(ThemeKeys.COMPACT, ThemeKeys.EXPRESSIVE)) {
            compose.runOnIdle {
                layout = choice
                flags = 0L
            }
            compose.onNodeWithText("Solstice").assertIsDisplayed()
            compose.onNodeWithText("Winter").performClick()
            compose.runOnIdle { flags = 3L shl Anime.SEASON_GRID_DISPLAY_MODE_BIT_OFFSET }
            compose.onNodeWithText("Winter").performClick()
        }
        assertEquals(List(4) { 73L }, opened)
    }

    @Test
    fun localPlaybackSelectionMissingRowsAndReturnToLongListKeepEpisodeIdentity() {
        val items = List(1000) { index ->
            val episode = Episode.create().copy(
                id = index.toLong(),
                name = "Item $index",
                previewUrl = if (index == 0) "fixture://episode" else null,
                seen = index == 0,
                bookmark = index == 1,
                fillermark = index == 1,
                lastSecondSeen = if (index == 1) 3000L else 0L,
                totalSeconds = 60000L,
            )
            val download = if (index == 1 || index == 700) Download.State.DOWNLOADED else Download.State.NOT_DOWNLOADED
            EpisodeList.Item(episode, download, 0)
        }
        var selected by mutableStateOf(false)
        var previews by mutableStateOf(true)
        var placeholder = Color.Unspecified
        var layout by mutableStateOf(ThemeKeys.COMPACT)
        var returned by mutableStateOf(false)
        var opened = -1L
        var toggled = -1L
        var filler = ""
        var bookmark = ""
        compose.setContent {
            val grid = rememberLazyGridState()
            placeholder = MaterialTheme.colorScheme.secondaryContainer
            val rows = items.toMutableList()
            if (selected) rows[0] = rows[0].copy(selected = true)
            if (returned) rows[700] = rows[700].copy(episode = rows[700].episode.copy(seen = true))
            val episodes = listOf(EpisodeList.MissingCount("first", 2)) + rows
            filler = stringResource(AYMR.strings.filler)
            bookmark = stringResource(MR.strings.action_filter_bookmarked)
            LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize().testTag("episodes"), state = grid) {
                item(key = "hero") { DetailsHero(anime, source.name, layout, 0.dp, {}) { _, _ -> } }
                sharedEpisodeItems(
                    enhanced = true,
                    anime = anime,
                    source = source,
                    showFileSize = false,
                    episodes = episodes,
                    isAnyEpisodeSelected = selected,
                    showSummaries = true,
                    showPreviews = previews,
                    episodeSwipeStartAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                    episodeSwipeEndAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                    onEpisodeClicked = { ep, _ -> opened = ep.id },
                    onDownloadEpisode = null,
                    onEpisodeSelected = { item, _, _ -> toggled = item.id },
                    onEpisodeSwipe = { _, _ -> },
                )
            }
        }
        for (choice in listOf(ThemeKeys.COMPACT, ThemeKeys.EXPRESSIVE)) {
            compose.runOnIdle { layout = choice }
            compose.onNodeWithText("Solstice").assertIsDisplayed()
            compose.onNodeWithText("Watched").assertExists()
            compose.onNode(hasText("Item 2") and hasText("Unwatched")).assertExists()
            compose.onNodeWithText("0:03/1:00").assertExists()
        }
        compose.onNodeWithText("Missing 2 episodes").assertExists()
        fun thumbnail(index: Int): Color {
            val row = compose.onNodeWithText("Item $index").captureToImage().toPixelMap()
            return row[80, row.height / 2]
        }
        compose.waitUntil(5000) { thumbnail(0) == Color.Red }
        assertEquals(placeholder, thumbnail(2))
        compose.runOnIdle { previews = false }
        assertEquals(placeholder, thumbnail(0))
        compose.onNodeWithText(filler, substring = true).assertExists()
        compose.onNodeWithContentDescription(bookmark).assertExists()
        compose.onNode(hasStateDescription("Downloaded"), useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Item 700").assertDoesNotExist()
        compose.runOnIdle { selected = true }
        compose.onNodeWithText("Item 0").assertIsSelected()
        compose.onNodeWithText("Item 1").performClick()
        assertEquals(1L, toggled)
        assertEquals(-1L, opened)
        compose.runOnIdle { selected = false }
        compose.onNodeWithTag("episodes").performScrollToIndex(702)
        compose.onNodeWithText("Item 700").performClick()
        assertEquals(700L, opened)
        compose.runOnIdle { returned = true }
        compose.onNodeWithText("Item 700").assertIsDisplayed()
        compose.onNodeWithText("Watched").assertIsDisplayed()
    }
}
