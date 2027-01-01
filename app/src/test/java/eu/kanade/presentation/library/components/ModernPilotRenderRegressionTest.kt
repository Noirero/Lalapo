package eu.kanade.presentation.library.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.SuccessResult
import eu.kanade.domain.ui.ThemeKeys
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.DesignStyle
import eu.kanade.domain.ui.model.ModernThemePreset
import eu.kanade.presentation.anime.DetailsHero
import eu.kanade.presentation.browse.GlobalSearchScope
import eu.kanade.presentation.browse.components.GlobalSearchToolbar
import eu.kanade.presentation.components.AppStateBanners
import eu.kanade.presentation.components.TabbedDialog
import eu.kanade.presentation.theme.BaseTachiyomiTheme
import eu.kanade.presentation.theme.LocalModernArtworkIdentity
import eu.kanade.presentation.theme.LocalModernVisualPalette
import eu.kanade.presentation.theme.LocalPersonalWallpaper
import eu.kanade.presentation.theme.ModernArtworkIdentity
import eu.kanade.presentation.theme.ModernSharpWallpaper
import eu.kanade.presentation.theme.PaletteSelection
import eu.kanade.presentation.theme.PersonalWallpaper
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.presentation.theme.WallpaperImages
import eu.kanade.presentation.theme.WallpaperRevision
import eu.kanade.presentation.theme.WallpaperStore
import eu.kanade.presentation.theme.asVisualPalette
import eu.kanade.presentation.theme.forSession
import eu.kanade.presentation.theme.headerWash
import eu.kanade.presentation.theme.modernWallpaperResource
import eu.kanade.presentation.theme.palette.Intensity
import eu.kanade.presentation.theme.palette.PalettePreset
import eu.kanade.presentation.theme.palette.PaletteSource
import eu.kanade.presentation.theme.palette.contrastOn
import eu.kanade.presentation.theme.prepareWallpaper
import eu.kanade.presentation.theme.rememberWallpaperRevision
import eu.kanade.presentation.theme.resolveModernLibraryChrome
import eu.kanade.presentation.theme.visibleWallpaper
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.ui.browse.source.browse.SourceFilterDialog
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.SourceFilter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.anime.model.AnimeCover
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategorySet
import tachiyomi.domain.library.model.LibraryGroup
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.TriStateItem
import tachiyomi.presentation.core.i18n.stringResource
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w432dp-h768dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
@OptIn(DelicateCoilApi::class)
class ModernPilotRenderRegressionTest(private val width: Int, private val dark: Boolean, private val fontScale: Float) {
    init {
        RuntimeEnvironment.setQualifiers("en-rUS-w${width}dp-h768dp-${if (dark) "night" else "notnight"}-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
    }

    @get:Rule
    val compose = createComposeRule()

    private val coverLoads = AtomicInteger()
    private lateinit var imageLoader: ImageLoader
    private val suffix get() = "${width}_${if (dark) "dark" else "light"}_font$fontScale"

    @Before
    fun configureFixture() {
        val resources = ApplicationProvider.getApplicationContext<Application>().resources
        assertEquals(width, resources.configuration.screenWidthDp)
        assertEquals(768, resources.configuration.screenHeightDp)
        assertEquals(fontScale, resources.configuration.fontScale, 0.001f)
        assertEquals(2f, resources.displayMetrics.density, 0.001f)
        val bitmap = Bitmap.createBitmap(240, 360, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        repeat(6) { band ->
            paint.color = if (band % 2 == 0) 0xFF444444.toInt() else 0xFFCCCCCC.toInt()
            canvas.drawRect(0f, band * 60f, 240f, (band + 1) * 60f, paint)
        }
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawRect(117f, 0f, 123f, 360f, paint)
        paint.color = 0xFF000000.toInt()
        canvas.drawRect(0f, 28f, 240f, 32f, paint)
        canvas.drawRect(0f, 328f, 240f, 332f, paint)
        imageLoader = ImageLoader.Builder(ApplicationProvider.getApplicationContext())
            .components {
                add(object : Interceptor {
                    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                        coverLoads.incrementAndGet()
                        return SuccessResult(bitmap.asImage(), chain.request, DataSource.MEMORY)
                    }
                })
            }
            .build()
        SingletonImageLoader.setUnsafe(imageLoader)
    }

    @After
    fun releaseFixture() {
        SingletonImageLoader.reset()
        imageLoader.shutdown()
    }

    @Test
    fun privateSessionMasksPersonalPixelsAndRestoresTheSameLocalRevision() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val root = File(app.noBackupFilesDir, "modern-wallpaper")
        root.mkdirs()
        val store = WallpaperStore.get(app)
        val photo = Bitmap.createBitmap(120, 240, Bitmap.Config.ARGB_8888)
        photo.eraseColor(android.graphics.Color.RED)
        val bytes = ByteArrayOutputStream()
        check(photo.compress(Bitmap.CompressFormat.PNG, 100, bytes))
        runBlocking {
            store.apply(prepareWallpaper(bytes.toByteArray().inputStream(), root))
        }
        val local = requireNotNull(store.state.value.revision)
        fun snapshot() = root.walkTopDown().filter { it.isFile }.associate {
            it.relativeTo(root).path to it.readBytes().contentHashCode()
        }
        val before = snapshot()
        val prefs = UiPreferences(InMemoryPreferenceStore()).apply {
            designStyle.set(DesignStyle.MODERN)
            visualId.set(PalettePreset.CUSTOM.id)
            paletteId.set(PaletteSource.MONOCHROME.id)
            customAccent.set("#DD1122")
            wallpaperExpected.set(true)
            wallpaperSync.set(true)
            wallpaperIntensity.set(Intensity.VIVID)
        }
        fun choices() = with(prefs) {
            listOf(
                designStyle.get(),
                visualId.get(),
                paletteId.get(),
                customAccent.get(),
                wallpaperExpected.get(),
                wallpaperSync.get(),
                wallpaperIntensity.get(),
            )
        }
        val initialChoices = choices()
        var active by mutableStateOf(false)
        var offline = ""
        var visibleId: String? = null
        compose.setContent {
            val revision = rememberWallpaperRevision(prefs, active)
            val selection = with(prefs) {
                val selected = PaletteSelection.read(
                    designStyle.get(),
                    visualId.get(),
                    paletteId.get(),
                    customAccent.get(),
                )
                requireNotNull(selected).copy(image = revision?.seeds, intensity = wallpaperIntensity.get())
            }
            BaseTachiyomiTheme(
                appTheme = AppTheme.DEFAULT,
                isAmoled = dark,
                designStyle = DesignStyle.MODERN,
                modernThemePreset = ModernThemePreset.CUSTOM,
                wallpaperEnabled = true,
                selection = selection,
                privateSession = active,
                wallpaper = revision,
            ) {
                offline = stringResource(MR.strings.label_downloaded_only)
                visibleId = LocalPersonalWallpaper.current?.id
                Column {
                    AppStateBanners(downloadedOnlyMode = true, incognitoMode = active, indexing = false)
                    Box(Modifier.fillMaxWidth().height(96.dp).testTag("blur"))
                    Box(
                        Modifier.fillMaxWidth().height(
                            96.dp,
                        ).testTag("sharp").background(MaterialTheme.colorScheme.surface),
                    ) {
                        ModernSharpWallpaper()
                    }
                    DetailsHero(
                        anime = Anime.create().copy(ogTitle = "Solstice"),
                        sourceName = "",
                        layout = if (dark) ThemeKeys.EXPRESSIVE else ThemeKeys.COMPACT,
                        top = 0.dp,
                        onCover = {},
                        search = { _, _ -> },
                    )
                }
            }
        }
        fun pixel(tag: String): Color {
            val pixels = compose.onNodeWithTag(tag).captureToImage().toPixelMap()
            return pixels[pixels.width / 2, pixels.height / 2]
        }
        val sharp = pixel("sharp")
        val blur = pixel("blur")
        assertTrue(sharp.red > sharp.green && blur.red > blur.green)
        compose.runOnIdle { active = true }
        compose.onNodeWithText("Private Session active").assertIsDisplayed()
        compose.onNodeWithText(offline).assertIsDisplayed()
        compose.onNodeWithText("Solstice").assertExists()
        assertEquals(null, visibleId)
        for (tag in listOf("blur", "sharp")) {
            val hidden = pixel(tag)
            assertEquals(hidden.green, hidden.red, 0.01f)
        }
        assertEquals(before, snapshot())
        assertEquals(initialChoices, choices())
        compose.runOnIdle { active = false }
        compose.onNodeWithText("Private Session active").assertDoesNotExist()
        assertEquals(local.id, visibleId)
        assertEquals(sharp, pixel("sharp"))
        assertEquals(blur, pixel("blur"))
        assertEquals(before, snapshot())
        assertEquals(initialChoices, choices())
    }

    @Test
    fun privateSessionAndOfflineRemainVisibleTogether() {
        val source = if (dark) PaletteSource.BLOOD_ECLIPSE else PaletteSource.MONOCHROME
        val selection = PaletteSelection(PalettePreset.EMERALD, source, "#DD1122")
        val resolved = selection.resolve(dark, amoled = dark, dynamic = null)
        val palette = requireNotNull(resolved.effects).asVisualPalette(resolved.scheme)
        val identity = ModernArtworkIdentity.EMERALD_FOLIAGE
        val artwork = requireNotNull(modernWallpaperResource(true, identity))
        var active by mutableStateOf(true)
        var offline = ""
        var visible: Int? = null
        compose.setContent {
            val session = palette.forSession(active)
            visible = session.visibleWallpaper(identity)
            offline = stringResource(MR.strings.label_downloaded_only)
            CompositionLocalProvider(
                LocalModernVisualPalette provides session,
                LocalModernArtworkIdentity provides identity,
            ) {
                MaterialTheme(colorScheme = requireNotNull(session.componentScheme)) {
                    Column {
                        AppStateBanners(downloadedOnlyMode = true, incognitoMode = active, indexing = false)
                        ModernLibraryActionButton(
                            onClick = {},
                            icon = Icons.Outlined.FilterList,
                            label = "Filter",
                            selected = true,
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("Private Session active").assertIsDisplayed()
        compose.onNodeWithText(offline).assertIsDisplayed()
        compose.onNodeWithText("Filter").assertIsSelected()
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        compose.runOnIdle {
            assertEquals(null, visible)
            active = false
        }
        compose.onNodeWithText("Private Session active").assertDoesNotExist()
        compose.onNodeWithText(offline).assertIsDisplayed()
        compose.runOnIdle { assertEquals(artwork, visible) }
    }

    @Test
    fun autoGridKeepsMeasuredCoverGutters() = grid(columns = 0)

    @Test
    fun fixedGridKeepsThreeTracks() = grid(columns = 3)

    @Test
    fun adaptiveTracksChangeAtMeasuredBreakpoints() {
        var containerWidth by mutableIntStateOf(275)
        render {
            LazyLibraryGrid(
                modifier = Modifier.width(containerWidth.dp),
                columns = 0,
                contentPadding = PaddingValues(0.dp),
            ) {
                items(6) { Box(Modifier.fillMaxWidth().height(72.dp).testTag("track")) }
            }
        }
        val cases = mapOf(275 to 1, 276 to 1, 283 to 1, 284 to 2, 407 to 2, 408 to 2, 411 to 2, 412 to 3)
        cases.filterKeys { it <= width }.forEach { (availableWidth, expectedColumns) ->
            compose.runOnIdle { containerWidth = availableWidth }
            val cells = compose.onAllNodesWithTag("track").fetchSemanticsNodes().map { it.boundsInRoot }
            val firstRow = cells.filter { kotlin.math.abs(it.top - cells.minOf { cell -> cell.top }) < 1f }
            assertEquals("Columns at ${availableWidth}dp", expectedColumns, firstRow.size)
        }
    }

    private fun grid(columns: Int) {
        render {
            LazyLibraryGrid(columns = columns, contentPadding = PaddingValues(0.dp)) {
                items(6) { index ->
                    AnimeCompactGridItem(
                        coverData = cover(index),
                        onClick = {},
                        onLongClick = {},
                        title = "Fixture $index",
                        isSelected = index == 0,
                        coverBadgeStart = {
                            DownloadsBadge(12)
                            UnseenBadge(3)
                        },
                        coverBadgeEnd = { LanguageBadge(false, "en") },
                        useModernLibraryTreatment = true,
                    )
                }
            }
        }
        compose.waitUntil(10_000) { coverLoads.get() >= 6 }
        compose.waitForIdle()
        val images = compose.onAllNodes(hasContentDescription(""), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.boundsInRoot }.sortedWith(compareBy({ it.top }, { it.left }))
        assertEquals(6, images.size)
        val firstRow = images.filter { kotlin.math.abs(it.top - images.first().top) < 1f }
        val expectedColumns = if (columns == 3 || width == 432) 3 else 2
        assertEquals(expectedColumns, firstRow.size)
        val density = compose.density.density
        assertEquals(18f * density, firstRow.first().left, 1.1f)
        assertEquals(18f * density, width * density - firstRow.last().right, 1.1f)
        firstRow.zipWithNext().forEach { (left, right) ->
            assertEquals(8f * density, right.left - left.right, 1.1f)
        }
        images.forEach { assertEquals(0.845f, it.width / it.height, 0.01f) }
        val downloads = compose.onAllNodesWithText("12", useUnmergedTree = true).fetchSemanticsNodes()
        val unseen = compose.onAllNodesWithText("3", useUnmergedTree = true).fetchSemanticsNodes()
        val languages = compose.onAllNodesWithText("EN", useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(6, downloads.size)
        assertEquals(6, unseen.size)
        assertEquals(6, languages.size)
        languages.indices.forEach { index ->
            assertTrue(
                "Language obscures download count",
                !languages[index].boundsInRoot.overlaps(downloads[index].boundsInRoot),
            )
            assertTrue(
                "Language obscures unseen count",
                !languages[index].boundsInRoot.overlaps(unseen[index].boundsInRoot),
            )
        }
        compose.onNode(hasText("Fixture 0") and hasClickAction()).assertIsSelected()
        assertModernPilotGolden("grid_${columns}_$suffix", compose.onRoot())
    }

    @Test
    fun comfortableTitleLeavesTheWashedWallpaperVisible() {
        val resolved = PaletteSelection(PalettePreset.CUSTOM, PaletteSource.MATCH_THEME, "#FF0000")
            .resolve(dark, false, null)
        val palette = requireNotNull(resolved.effects).asVisualPalette(resolved.scheme)
        val scheme = requireNotNull(palette.componentScheme)
        var image by mutableStateOf(Bitmap.createBitmap(120, 240, Bitmap.Config.ARGB_8888))
        var showCard by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(
                LocalModernVisualPalette provides palette,
                LocalModernArtworkIdentity provides ModernArtworkIdentity.CUSTOM_WAVES,
            ) {
                MaterialTheme(colorScheme = scheme) {
                    Box(Modifier.fillMaxSize()) {
                        PersonalWallpaper(image, sharp = true)
                        if (showCard) {
                            Box(Modifier.padding(16.dp).width(148.dp)) {
                                AnimeComfortableGridItem(
                                    coverData = cover(0),
                                    title = "Sun",
                                    onClick = {},
                                    onLongClick = {},
                                    isSelected = false,
                                    useModernLibraryTreatment = true,
                                )
                            }
                        }
                    }
                }
            }
        }
        for (pattern in listOf(listOf(Color.White), listOf(Color.Black), listOf(Color.White, Color.Black, Color.Red))) {
            val bitmap = Bitmap.createBitmap(120, 240, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint()
            repeat(240) { y ->
                paint.color = pattern[y % pattern.size].toArgb()
                canvas.drawRect(0f, y.toFloat(), 120f, y + 1f, paint)
            }
            compose.runOnIdle {
                showCard = false
                image = bitmap
            }
            val wallpaper = compose.onRoot().captureToImage().toPixelMap()
            compose.runOnIdle { showCard = true }
            val title = compose.onNodeWithText("Sun", useUnmergedTree = true).assertIsDisplayed()
            val bounds = title.fetchSemanticsNode().boundsInRoot
            val page = compose.onRoot().captureToImage().toPixelMap()
            // Compare the same screen coordinates, including the blank second line reserved by the grid.
            val columns = bounds.left.toInt() until bounds.right.toInt()
            val rows = bounds.top.toInt() until bounds.bottom.toInt()
            var unchanged = 0
            var ink = 0
            for (y in rows) {
                for (x in columns) {
                    if (page[x, y] == wallpaper[x, y]) unchanged++
                    if (page[x, y] == scheme.onBackground) ink++
                    assertTrue(scheme.onBackground.contrastOn(wallpaper[x, y]) >= 4.5f)
                }
            }
            assertTrue("Title ink missing on $pattern", ink > 0)
            assertTrue("Title obscures wallpaper on $pattern", unchanged > columns.count() * rows.count() / 2)
        }
    }

    @Test
    fun comfortableAndListUseTheirOwnRecipes() {
        var expectedTitleColor = Color.Unspecified
        render {
            expectedTitleColor = MaterialTheme.colorScheme.onBackground
            Column {
                Row {
                    repeat(2) { index ->
                        Box(Modifier.weight(1f)) {
                            AnimeComfortableGridItem(
                                coverData = cover(index),
                                title = "Comfortable $index",
                                onClick = {},
                                onLongClick = {},
                                isSelected = index == 0,
                                coverBadgeStart = {
                                    DownloadsBadge(12)
                                    UnseenBadge(3)
                                },
                                coverBadgeEnd = { LanguageBadge(false, "en") },
                                useModernLibraryTreatment = true,
                            )
                        }
                    }
                }
                AnimeListItem(
                    coverData = cover(2),
                    title = "List fixture",
                    onClick = {},
                    onLongClick = {},
                    isSelected = true,
                    badge = {
                        DownloadsBadge(12)
                        UnseenBadge(3)
                        LanguageBadge(true, "")
                    },
                    useModernLibraryTreatment = true,
                )
            }
        }
        compose.waitUntil(10_000) { coverLoads.get() >= 3 }
        compose.waitForIdle()
        compose.onNodeWithText("List fixture").assertIsDisplayed()
        val titlePixels = compose.onNodeWithText("Comfortable 1", useUnmergedTree = true).captureToImage().toPixelMap()
        assertTrue(
            "Unselected title must paint with the application's onBackground color",
            (0 until titlePixels.height).any { y ->
                (0 until titlePixels.width).any { x -> titlePixels[x, y].toArgb() == expectedTitleColor.toArgb() }
            },
        )
        assertModernPilotGolden("rows_$suffix", compose.onRoot())
    }

    @Test
    fun compactBadgesKeepCompleteTextAtLargeCounts() = overflowingBadges(comfortable = false)

    @Test
    fun comfortableBadgesKeepCompleteTextAtLargeCounts() = overflowingBadges(comfortable = true)

    private fun overflowingBadges(comfortable: Boolean) {
        data class Counts(val downloads: Int, val unseen: Long, val language: String)
        val cases = listOf(
            Counts(12, 3, "en"),
            Counts(123, 45, "en"),
            Counts(100, 100, "en"),
            Counts(1000, 1000, "en"),
            Counts(100, 100, ""),
            Counts(0, 1000, "en"),
            Counts(0, 0, "zh-Hans"),
            Counts(12, 3, "zh-Hans"),
            Counts(0, 0, ""),
            Counts(Int.MAX_VALUE, Long.MAX_VALUE, "pt-BR"),
        )
        var counts by mutableStateOf(cases.first())
        val clicks = AtomicInteger()
        render {
            Box(Modifier.width(if (width == 320) 98.dp else 144.dp)) {
                val start: @Composable RowScope.() -> Unit = {
                    DownloadsBadge(counts.downloads)
                    UnseenBadge(counts.unseen)
                }
                val end: @Composable RowScope.() -> Unit = {
                    LanguageBadge(false, counts.language)
                }
                if (comfortable) {
                    AnimeComfortableGridItem(
                        coverData = cover(0),
                        title = "Badge fixture",
                        onClick = { clicks.incrementAndGet() },
                        onLongClick = {},
                        coverBadgeStart = start,
                        coverBadgeEnd = end,
                        useModernLibraryTreatment = true,
                    )
                } else {
                    AnimeCompactGridItem(
                        coverData = cover(0),
                        title = "Badge fixture",
                        onClick = { clicks.incrementAndGet() },
                        onLongClick = {},
                        coverBadgeStart = start,
                        coverBadgeEnd = end,
                        useModernLibraryTreatment = true,
                    )
                }
            }
        }
        compose.waitUntil(10_000) { coverLoads.get() > 0 }
        cases.forEach { fixture ->
            compose.runOnIdle { counts = fixture }
            val texts = buildList {
                if (fixture.downloads > 0) add(fixture.downloads.toString())
                if (fixture.unseen > 0) add(fixture.unseen.toString())
                if (fixture.language.isNotEmpty()) add(fixture.language.uppercase())
            }
            val badgeBounds = texts.groupingBy { it }.eachCount().flatMap { (text, count) ->
                val nodes = compose.onAllNodesWithText(text, useUnmergedTree = true)
                assertEquals(count, nodes.fetchSemanticsNodes().size)
                (0 until count).map { index ->
                    val layouts = mutableListOf<TextLayoutResult>()
                    nodes[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                    val layout = layouts.single()
                    assertEquals("Hidden text in $fixture", text.length, layout.getLineEnd(layout.lineCount - 1))
                    assertTrue("Clipped height in $fixture", layout.multiParagraph.height <= layout.size.height + 1f)
                    repeat(layout.lineCount) { line ->
                        assertTrue("Clipped left edge in $fixture", layout.getLineLeft(line) >= -1f)
                        assertTrue(
                            "Clipped right edge in $fixture",
                            layout.getLineRight(line) <= layout.size.width + 1f,
                        )
                        assertTrue("Ellipsized badge in $fixture", !layout.isLineEllipsized(line))
                    }
                    nodes[index].fetchSemanticsNode().boundsInRoot
                }
            }
            val card = compose.onNode(hasText("Badge fixture") and hasClickAction()).fetchSemanticsNode().boundsInRoot
            badgeBounds.forEachIndexed { index, bounds ->
                assertTrue(
                    "Badge outside card in $fixture",
                    card.contains(bounds.topLeft) && card.contains(bounds.bottomRight),
                )
                badgeBounds.drop(index + 1).forEach { other ->
                    assertTrue("Overlapping badge text in $fixture", !bounds.overlaps(other))
                }
            }
            val image = compose.onNode(
                hasContentDescription(""),
                useUnmergedTree = true,
            ).fetchSemanticsNode().boundsInRoot
            assertEquals(0.845f, image.width / image.height, 0.01f)
        }
        compose.runOnIdle { counts = Counts(100, 100, "zh-Hans") }
        assertModernPilotGolden("badges_${if (comfortable) "comfortable" else "compact"}_$suffix", compose.onRoot())
        compose.onNode(hasText("Badge fixture") and hasClickAction()).performClick()
        assertEquals(1, clicks.get())
    }

    @Test
    fun headerCategoryAndSearchStatesRenderWithoutChangingCallbacks() {
        var query: String? by mutableStateOf(null)
        val filterCalls = AtomicInteger()
        render {
            Header(query, { query = it }, { filterCalls.incrementAndGet() }, showSet = false)
        }
        assertModernPilotGolden("header_$suffix", compose.onRoot())
        compose.onNode(hasText("Filter") and hasClickAction()).performClick()
        assertEquals(1, filterCalls.get())
    }

    @Composable
    private fun Header(
        query: String? = null,
        search: (String?) -> Unit = {},
        filter: () -> Unit = {},
        showSet: Boolean = true,
        total: Int? = null,
    ) {
        val categories = if (showSet) {
            emptyList()
        } else {
            listOf(Category(1, "Watching", 0, 0, false), Category(2, "Completed", 1, 0, false))
        }
        LibraryToolbar(
            hasActiveFilters = true,
            selectedCount = 0,
            title = LibraryToolbarTitle("Pustaka", total),
            sets = if (showSet) listOf(CategorySet(1, "default", "Utama", 0, 0, 0)) else emptyList(),
            activeSetKey = "default",
            categories = categories,
            activeCategoryIndex = 0, showCategoryTabs = true,
            groupType = LibraryGroup.UNGROUPED, hasCategories = categories.isNotEmpty(),
            getItemCountForCategory = { 6 },
            onClickSettings = {}, onClickUnselectAll = {}, onClickSelectAll = {}, onClickInvertSelection = {},
            onSelectSet = {}, onManageSets = {}, onSelectCategory = {},
            onClickFilter = filter, onClickSort = {}, onClickRefresh = {},
            onClickGlobalUpdate = {}, onClickOpenRandomAnime = {},
            searchQuery = query, onSearchQueryChange = search, scrollBehavior = null,
        )
    }

    private fun assertCompactHeader() {
        compose.onNodeWithText("Pustaka", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Koleksi anime kamu", useUnmergedTree = true).assertDoesNotExist()
        val search = compose.onNode(hasSetTextAction()).fetchSemanticsNode().touchBoundsInRoot
        fun button(label: String) = compose.onNodeWithText(label).fetchSemanticsNode().touchBoundsInRoot
        val set = button("Set: Utama")
        val filter = button("Filter")
        val sort = button("Sort")
        val minimum = with(compose.density) { 48.dp.toPx() }
        for (target in listOf(search, set, filter, sort)) {
            assertTrue("Touch bounds: $target", target.width >= minimum && target.height >= minimum)
        }
        val gap = (set.top - search.bottom) / compose.density.density
        assertTrue("Search to Set gap: $gap dp", gap in 0f..14f)
        assertTrue(set.bottom <= filter.top && set.bottom <= sort.top)
        assertTrue(filter.right <= sort.left)
    }

    @Test
    fun optionalCountStaysBesideSearchWithoutMovingSetOrBreakingSearch() {
        var query: String? by mutableStateOf(null)
        var total: Int? by mutableStateOf(null)
        render { Header(query, { query = it }, total = total) }
        assertCompactHeader()
        val top = compose.onNodeWithText("Set: Utama").fetchSemanticsNode().boundsInRoot.top
        compose.runOnIdle { total = 123 }
        compose.onNodeWithText("123").assertIsDisplayed()
        assertCompactHeader()
        assertEquals(top, compose.onNodeWithText("Set: Utama").fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.onNode(hasSetTextAction()).performTextInput("Sun")
        compose.runOnIdle { assertEquals("Sun", query) }
    }

    @Test
    fun personalWallpaperRunsThroughSearchAndSetAndDisappearsInPrivateSession() {
        val source = if (width == 432) PaletteSource.MONOCHROME else PaletteSource.MATCH_THEME
        val selection = PaletteSelection(PalettePreset.CUSTOM, source, "#FF0000")
        var image by mutableStateOf(Bitmap.createBitmap(120, 240, Bitmap.Config.ARGB_8888))
        var showHeader by mutableStateOf(false)
        var privateSession by mutableStateOf(false)
        var hintInk = Color.Unspecified
        compose.setContent {
            val revision = WallpaperRevision(
                "fixture",
                WallpaperImages(image, image, image),
                requireNotNull(PalettePreset.EMERALD.seeds),
            )
            BaseTachiyomiTheme(
                AppTheme.DEFAULT,
                dark && width == 320,
                DesignStyle.MODERN,
                ModernThemePreset.CUSTOM,
                wallpaperEnabled = true,
                selection = selection,
                privateSession = privateSession,
                wallpaper = revision,
            ) {
                val colors = MaterialTheme.colorScheme
                hintInk = colors.onSurfaceVariant
                Box(Modifier.fillMaxSize().background(colors.surface)) {
                    ModernSharpWallpaper()
                    if (showHeader) Header()
                }
            }
        }
        var hidden: IntArray? = null
        val searchPixels = mutableSetOf<Int>()
        val gutterPixels = mutableSetOf<Int>()
        for (pattern in listOf(listOf(Color.White), listOf(Color.Black), listOf(Color.Red, Color.White, Color.Black))) {
            val bitmap = Bitmap.createBitmap(120, 240, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint()
            repeat(240) { y ->
                paint.color = pattern[y % pattern.size].toArgb()
                canvas.drawRect(0f, y.toFloat(), 120f, y + 1f, paint)
            }
            compose.runOnIdle {
                privateSession = false
                showHeader = false
                image = bitmap
            }
            val behind = compose.onRoot().captureToImage().toPixelMap()
            compose.runOnIdle { showHeader = true }
            val search = compose.onNode(
                hasSetTextAction(),
            ).assertHeightIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot
            assertCompactHeader()
            val set = compose.onNodeWithText("Set: Utama").fetchSemanticsNode().boundsInRoot
            val page = compose.onRoot().captureToImage().toPixelMap()
            // Follow the same wallpaper column from the search bar to the bottom of the page.
            for (y in 0 until page.height) {
                assertEquals("Wallpaper cut at y=$y", behind[2, y], page[2, y])
            }
            val field = page[search.right.toInt() - 24, search.center.y.toInt()]
            assertTrue(hintInk.contrastOn(field) >= 4.5f)
            searchPixels += field.toArgb()
            gutterPixels += page[2, set.center.y.toInt()].toArgb()
            compose.runOnIdle { privateSession = true }
            val masked = compose.onRoot().captureToImage().toPixelMap()
            val height = set.bottom.toInt()
            val pixels = IntArray(masked.width * height) { masked[it % masked.width, it / masked.width].toArgb() }
            hidden?.let { assertTrue("Private header leaked wallpaper", it.contentEquals(pixels)) }
            hidden = pixels
        }
        assertTrue("Search surface hid the wallpaper", searchPixels.size > 1)
        assertTrue("Set gutter hid the wallpaper", gutterPixels.size > 1)
    }

    @Test
    fun authoredArtworkShowsThroughTheHeaderAndFadesIntoContent() {
        val source = if (width == 432) PaletteSource.MATCH_THEME else PaletteSource.BLOOD_ECLIPSE
        val result = PaletteSelection(
            PalettePreset.EMERALD,
            source,
            "#FF0000",
        ).resolve(dark, dark && width == 320, null)
        val palette = requireNotNull(result.effects).asVisualPalette(result.scheme)
        val scheme = requireNotNull(palette.componentScheme)
        val identity = ModernArtworkIdentity.EMERALD_FOLIAGE
        val chrome = requireNotNull(resolveModernLibraryChrome(palette, identity))
        val wash = chrome.headerWash(scheme.background)
        var showHeader by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(
                LocalModernVisualPalette provides palette,
                LocalModernArtworkIdentity provides identity,
            ) {
                MaterialTheme(colorScheme = scheme) {
                    Box(Modifier.fillMaxSize().background(scheme.background)) {
                        ModernSharpWallpaper()
                        if (showHeader) Box(Modifier.testTag("header")) { Header() }
                    }
                }
            }
        }
        val behind = compose.onRoot().captureToImage().toPixelMap()
        compose.runOnIdle { showHeader = true }
        val bottom = compose.onNodeWithTag("header").fetchSemanticsNode().boundsInRoot.bottom.toInt()
        val page = compose.onRoot().captureToImage().toPixelMap()
        assertCompactHeader()
        val search = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        val field = page[search.right.toInt() - 32, search.center.y.toInt()]
        assertTrue(chrome.content.contrastOn(field) >= 4.5f)
        assertTrue(chrome.contentMuted.contrastOn(field) >= 4.5f)
        val fade = with(compose.density) { 48.dp.roundToPx() }
        val samples = mutableSetOf<Int>()
        for (y in 0 until page.height) {
            val remaining = ((bottom - y) / fade.toFloat()).coerceIn(0f, 1f)
            val expected = wash.copy(alpha = wash.alpha * remaining).compositeOver(behind[2, y])
            val actual = page[2, y]
            assertEquals(expected.red, actual.red, 0.02f)
            assertEquals(expected.green, actual.green, 0.02f)
            assertEquals(expected.blue, actual.blue, 0.02f)
            if (y < search.bottom) samples += actual.toArgb()
        }
        assertTrue("Expected artwork under the header", samples.size > 2)
    }

    @Test
    fun sourceFilterOpensFromAControlAndKeepsUpdateResetApplyIndependent() {
        val option = object : AnimeFilter.CheckBox("Fixture option") {}
        val filters = AnimeFilterList(AnimeFilter.Header("Source fixture"), AnimeFilter.Separator(), option)
        val updates = AtomicInteger()
        val resets = AtomicInteger()
        val applied = AtomicInteger()
        lateinit var resetLabel: String
        lateinit var applyLabel: String
        render {
            var show by remember { mutableStateOf(false) }
            var revision by remember { mutableIntStateOf(0) }
            Button(onClick = { show = true }) { Text("Open source filters") }
            resetLabel = stringResource(MR.strings.action_reset)
            applyLabel = stringResource(MR.strings.action_filter)
            if (show) {
                @Suppress("UNUSED_EXPRESSION")
                revision
                SourceFilterDialog(
                    onDismissRequest = { show = false },
                    filters = filters,
                    onReset = {
                        option.state = false
                        revision++
                        resets.incrementAndGet()
                    },
                    onFilter = { applied.incrementAndGet() },
                    onUpdate = {
                        revision++
                        updates.incrementAndGet()
                    },
                )
            }
        }
        compose.onNodeWithText("Open source filters").performClick()
        assertModernPilotGolden("source_default_$suffix", compose.onNode(isDialog()))
        compose.onNodeWithText("Fixture option").performClick()
        assertTrue(option.state)
        assertEquals(1, updates.get())
        assertModernPilotGolden("source_selected_$suffix", compose.onNode(isDialog()))
        compose.onNodeWithText(resetLabel).performClick()
        assertEquals(1, resets.get())
        assertEquals(0, applied.get())
        compose.onNodeWithText(applyLabel).performClick()
        assertEquals(1, applied.get())
    }

    @Test
    fun librarySheetWrapperKeepsTabsAndDisabledState() {
        render {
            TabbedDialog(
                onDismissRequest = {},
                tabTitles = listOf("Filter", "Sort", "Display", "Group"),
                modifier = Modifier.testTag("sheet"),
            ) { page ->
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    Text("Page $page")
                    TriStateItem(label = "Unavailable option", state = TriState.DISABLED, enabled = false, onClick = {})
                }
            }
        }
        compose.onNodeWithText("Unavailable option").assertIsDisplayed().assertIsNotEnabled()
        val bounds = compose.onNodeWithTag("sheet").fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.width <= 460f * compose.density.density + 1f)
        assertModernPilotGolden("sheet_filter_$suffix", compose.onNode(isDialog()))
        compose.onNodeWithText("Sort").performClick()
        compose.onNodeWithText("Sort").assertIsSelected()
        compose.onNodeWithText("Page 1").assertIsDisplayed()
        assertModernPilotGolden("sheet_sort_$suffix", compose.onNode(isDialog()))
    }

    @Test
    fun globalSearchKeepsInputSubmitAndSourceFilterState() {
        val submitted = mutableListOf<String>()
        var sourceFilter by mutableStateOf(SourceFilter.PinnedOnly)
        lateinit var allLabel: String
        render {
            var query: String? by remember { mutableStateOf("") }
            allLabel = stringResource(MR.strings.all)
            GlobalSearchToolbar(
                searchQuery = query, progress = 0, total = 0, navigateUp = {},
                onChangeSearchQuery = { query = it }, onSearch = { submitted += it },
                searchScope = GlobalSearchScope.Sources,
                hideSourceFilter = false, sourceFilter = sourceFilter,
                onChangeSearchFilter = { sourceFilter = it },
                onlyShowHasResults = false, onToggleResults = {},
                scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(),
            )
        }
        compose.onNode(hasSetTextAction()).performTextInput("Neutral fixture")
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(listOf("Neutral fixture"), submitted)
        compose.onAllNodesWithText(allLabel).onLast().performClick()
        assertEquals(SourceFilter.All, sourceFilter)
        assertModernPilotGolden("global_search_$suffix", compose.onRoot())
    }

    @Test
    fun globalSearchShortQueryPaintsCompleteLine() {
        render {
            GlobalSearchToolbar(
                searchQuery = "Query", progress = 0, total = 0, navigateUp = {},
                onChangeSearchQuery = {}, onSearch = {},
                hideSourceFilter = true, sourceFilter = SourceFilter.All, onChangeSearchFilter = {},
                onlyShowHasResults = false, onToggleResults = {},
                scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(),
            )
        }
        val field = compose.onNode(hasSetTextAction())
        val layouts = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val text = layouts.single()
        assertTrue(
            "Query paragraph is clipped: ${text.multiParagraph.height}px in ${text.size.height}px",
            text.size.height >= text.multiParagraph.height - 1f,
        )
        assertModernPilotGolden("global_short_query_$suffix", compose.onRoot())
    }

    private fun render(content: @Composable () -> Unit) {
        compose.setContent {
            TachiyomiPreviewTheme(designStyle = DesignStyle.MODERN) {
                CompositionLocalProvider(
                    LocalTextStyle provides MaterialTheme.typography.bodySmall,
                    LocalContentColor provides MaterialTheme.colorScheme.onBackground,
                ) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
    }

    private fun cover(index: Int) = AnimeCover(index.toLong(), 0, false, "fixture://cover/$index", 0)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}dp dark={1} font={2}")
        fun fixtures() = listOf(
            arrayOf<Any>(432, false, 1f),
            arrayOf<Any>(432, true, 1f),
            arrayOf<Any>(320, false, 2f),
            arrayOf<Any>(320, true, 2f),
        )
    }
}
