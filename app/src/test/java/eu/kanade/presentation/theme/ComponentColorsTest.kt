package eu.kanade.presentation.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import eu.kanade.presentation.theme.colorscheme.MonetCompatColorScheme
import eu.kanade.presentation.theme.palette.Intensity
import eu.kanade.presentation.theme.palette.PalettePreset
import eu.kanade.presentation.theme.palette.PaletteSource
import eu.kanade.presentation.theme.palette.Seeds
import eu.kanade.presentation.theme.palette.contrastOn
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.presentation.core.components.material.SECONDARY_ALPHA
import java.security.MessageDigest

class ComponentColorsTest {
    @Test
    fun `library search and controls stay legible through the wallpaper`() {
        var minimum = Float.MAX_VALUE
        var maximumAlpha = 0f
        for ((dark, amoled) in listOf(false to false, true to false, true to true)) {
            val dynamic = MonetCompatColorScheme.generateColorSchemeFromSeed(Color(0xFF228844), dark)
            for (source in PaletteSource.entries) {
                for (preset in PalettePreset.entries) {
                    val selection = PaletteSelection(preset, source, "#FF0000")
                    val result = selection.resolve(dark, amoled, dynamic)
                    val palette = requireNotNull(result.effects).asVisualPalette(result.scheme)
                    val scheme = requireNotNull(palette.componentScheme)
                    val identity = ModernThemeDefinitions.find(preset.artworkPreset)?.artworkIdentity
                    val chrome = resolveModernLibraryChrome(palette, identity)
                    val search = chrome?.searchSurface()
                    val washes = chrome?.let { listOf(it.headerWash(scheme.background)) } ?: scheme.wallpaperWash(true)
                    val label = "$source $preset dark=$dark amoled=$amoled"
                    fun verify(ink: Color, fill: Color) {
                        val ratio = ink.contrastOn(fill)
                        minimum = minOf(minimum, ratio)
                        assertTrue(ratio >= 4.5f, "$label: $ink on $fill = $ratio")
                    }
                    for (wash in washes) {
                        assertTrue(wash.alpha < 1f, "Opaque header: $label")
                        maximumAlpha = maxOf(maximumAlpha, wash.alpha)
                        for (pixel in listOf(Color.Black, Color.White, Color.Red, Color.Green, Color.Blue)) {
                            val fill = wash.compositeOver(pixel)
                            if (chrome != null) {
                                for (panel in listOf(chrome.surfaceStart, chrome.surfaceEnd)) {
                                    verify(chrome.titleColor, panel)
                                    verify(chrome.content, panel)
                                }
                            } else {
                                verify(scheme.primary, scheme.surfaceContainer.copy(alpha = 0.78f).compositeOver(fill))
                                verify(
                                    scheme.onSurface,
                                    scheme.surfaceContainer.copy(alpha = 0.78f).compositeOver(fill),
                                )
                                verify(scheme.primary, palette.surfaceGradientStart)
                                verify(scheme.primary, palette.surfaceGradientMiddle)
                                verify(scheme.primary, palette.surfaceGradientEnd)
                            }
                            val stops = if (search == null) {
                                listOf(0.70f, 0.86f).map { scheme.surfaceContainer.copy(alpha = it) }
                            } else {
                                listOf(search.surfaceStart, search.surfaceEnd)
                            }
                            for (stop in stops) {
                                assertTrue(stop.alpha < 1f, "Opaque search: $label")
                                val field = stop.compositeOver(fill)
                                verify(search?.content ?: scheme.onSurface, field)
                                verify(search?.contentMuted ?: scheme.onSurfaceVariant, field)
                            }
                        }
                    }
                }
            }
        }
        println("Library header: minimum contrast=$minimum maximum wash alpha=$maximumAlpha")
    }

    @Test
    fun `details hero labels and pressed controls follow the selected palette across artwork extremes`() {
        var minimum = Float.MAX_VALUE
        for ((dark, amoled) in listOf(false to false, true to false, true to true)) {
            for (source in PaletteSource.entries) {
                for (preset in listOf(PalettePreset.EMERALD, PalettePreset.CUSTOM)) {
                    val selected = PaletteSelection(preset, source, "#FF0000")
                    val result = selected.resolve(dark, amoled, null)
                    val scheme =
                        requireNotNull(requireNotNull(result.effects).asVisualPalette(result.scheme).componentScheme)
                    fun checkPair(ink: Color, fill: Color) {
                        for (background in listOf(fill, fill.pressed(ink))) {
                            val ratio = ink.contrastOn(background)
                            minimum = minOf(minimum, ratio)
                            assertTrue(ratio >= 4.5f, "$selected dark=$dark amoled=$amoled: $ratio")
                        }
                    }
                    with(scheme) {
                        for (pixel in listOf(
                            Color.White,
                            Color.Black,
                            Color.Red,
                            Color.Green,
                            Color.Blue,
                            Color.Gray,
                        )) {
                            val wash = artworkWash()
                            assertTrue(wash.alpha < 1f, "Artwork hidden by $selected")
                            val hero = wash.compositeOver(pixel)
                            checkPair(onSurface, hero)
                            val panel = surfaceContainer.copy(alpha = 0.86f).compositeOver(hero)
                            checkPair(onSurface, panel)
                            checkPair(primary, panel)
                            checkPair(onSurface, surfaceContainerLow.copy(alpha = 0.86f).compositeOver(hero))
                            assertTrue(error.contrastOn(panel) >= 4.5f)
                            checkPair(onSurface, surface)
                            val page = pageBackdrop().compositeOver(pixel)
                            checkPair(primary, page)
                            checkPair(onBackground, page)
                        }
                        checkPair(onSurface, surfaceContainerLow)
                        checkPair(onSurface, surfaceContainer)
                        checkPair(onSecondaryContainer, secondaryContainer)
                        checkPair(onPrimaryContainer, primaryContainer)
                        checkPair(primary, surfaceContainer)
                        checkPair(onPrimary, primary)
                    }
                }
            }
        }
        println("Minimum Details contrast: $minimum")
    }

    @Test
    fun `adaptive background keeps manual accent and independent palette priority across image extremes`() {
        val manual = PaletteSelection(PalettePreset.CUSTOM, PaletteSource.MATCH_THEME, "#CC1122")
        val emerald = requireNotNull(PalettePreset.EMERALD.seeds)
        val variants = Intensity.entries.map { intensity ->
            manual.copy(image = emerald, intensity = intensity).resolve(true, false, null).scheme.primary
        }
        assertEquals(3, variants.distinct().size)
        val extremes = listOf(Color.Black, Color.White, Color.Gray, Color.Red, Color.Green, Color.Blue, Color.Magenta)
        val images = listOf(emerald, Seeds(Color.Red, Color.Green, Color.Blue)) +
            extremes.map { Seeds(it, it, it) }
        var minimum = Float.MAX_VALUE
        for ((dark, amoled) in listOf(false to false, true to false, true to true)) {
            for (source in listOf(
                PaletteSource.MATCH_THEME,
                PaletteSource.MONOCHROME,
                PaletteSource.BLOOD_ECLIPSE,
                PaletteSource.SHANA,
            )) {
                val base = manual.copy(source = source)
                val original = base.resolve(dark, amoled, null)
                for (image in images) {
                    for (intensity in Intensity.entries) {
                        val selection = base.copy(image = image, intensity = intensity)
                        val result = selection.resolve(dark, amoled, null)
                        assertEquals(original.effects, selection.copy(image = null).resolve(dark, amoled, null).effects)
                        if (source != PaletteSource.MATCH_THEME) assertEquals(original.effects, result.effects)
                        val palette = requireNotNull(result.effects).asVisualPalette(result.scheme)
                        val scheme = requireNotNull(palette.componentScheme)
                        fun verify(text: Color, fill: Color) {
                            val ratio = text.contrastOn(fill)
                            assertTrue(ratio >= 4.5f, "$selection dark=$dark amoled=$amoled $text on $fill: $ratio")
                            minimum = minOf(minimum, ratio)
                        }
                        for (sharp in listOf(true, false)) {
                            for (wash in scheme.wallpaperWash(sharp)) {
                                for (pixel in extremes) {
                                    val underlay = wash.compositeOver(pixel)
                                    val fill = if (sharp) underlay else scheme.pageBackdrop().compositeOver(underlay)
                                    verify(scheme.onBackground, fill)
                                    verify(scheme.onSurface, fill)
                                    verify(scheme.onSurfaceVariant, fill)
                                    verify(scheme.onBackground.copy(alpha = SECONDARY_ALPHA).compositeOver(fill), fill)
                                    verify(scheme.onSurface, fill.pressed(scheme.onSurface))
                                    verify(scheme.primary, fill.pressed(scheme.primary))
                                    val glass = scheme.surfaceContainer.copy(alpha = 0.70f).compositeOver(fill)
                                    verify(scheme.onSurfaceVariant, glass)
                                    verify(scheme.primary, glass.pressed(scheme.primary))
                                    for (panel in listOf(
                                        palette.surfaceGradientStart,
                                        palette.surfaceGradientMiddle,
                                        palette.surfaceGradientEnd,
                                    )) {
                                        verify(scheme.onSurface, panel.compositeOver(fill))
                                    }
                                }
                            }
                        }
                        for (fill in listOf(palette.activeGradientStart, palette.activeGradientEnd)) {
                            verify(palette.accentGradientContentColor, fill.pressed(palette.accentGradientContentColor))
                        }
                    }
                }
            }
        }
        println("Minimum personal wallpaper contrast: $minimum")
    }

    private fun ModernLibraryChrome.colors() = listOf(
        surfaceStart, surfaceEnd, border, borderGlow, selectedStart, selectedEnd,
        selectedBorder, content, contentMuted, selectedContent, titleColor, headerSubtitleColor,
    )

    @Test
    fun `previous chrome retains all twelve authored colors per artwork from beta 6ce91188`() {
        val digest = MessageDigest.getInstance("SHA-256")
        val previous = ModernVisualPalette.Standard.copy(isModern = true)
        assertSame(previous, previous.forSession(true))
        for (definition in ModernThemeDefinitions.authoredBuiltIns) {
            val chrome = requireNotNull(resolveModernLibraryChrome(previous, definition.artworkIdentity))
            chrome.colors().forEach { digest.update(it.value.toString().toByteArray()) }
            assertEquals(chrome.selectedBorder, chrome.focusBorder)
            assertFalse(chrome.usesPalette)
        }
        assertEquals(
            "e0768fe72ae83cd4a3a27e68b1d1214db1bd7c26c8a0b7fcf4252bd201d0525d",
            digest.digest().joinToString("") { "%02x".format(it) },
        )
    }

    @Test
    fun `components follow the independent palette including pressed controls and both banners`() {
        var minimumActive = Float.MAX_VALUE
        var minimumPanel = Float.MAX_VALUE
        var minimumBanner = Float.MAX_VALUE
        for ((dark, amoled) in listOf(false to false, true to false, true to true)) {
            val dynamic = MonetCompatColorScheme.generateColorSchemeFromSeed(Color(0xFF228844), dark)
            for (source in PaletteSource.entries) {
                var reference: List<Color>? = null
                for (preset in PalettePreset.entries) {
                    val selection = PaletteSelection(preset, source, "#DD1122")
                    val resolved = selection.resolve(dark, amoled, dynamic)
                    val palette = requireNotNull(resolved.effects).asVisualPalette(resolved.scheme)
                    val scheme = requireNotNull(palette.componentScheme)
                    val label = "$preset $source dark=$dark amoled=$amoled"
                    fun check(ink: Color, panel: Color, minimum: Float = 4.5f): Float {
                        assertEquals(1f, panel.alpha, label)
                        val ratio = ink.contrastOn(panel)
                        assertTrue(ratio >= minimum, "$label $ink on $panel: $ratio < $minimum")
                        return ratio
                    }
                    with(scheme) {
                        minimumBanner = minOf(minimumBanner, check(onPrimary, primary), check(onTertiary, tertiary))
                        check(onSecondary, secondary)
                        check(onError, error)
                        check(onSurfaceVariant, surfaceVariant)
                        check(inverseOnSurface, inverseSurface)
                        check(inversePrimary, inverseSurface)
                        check(inversePrimary, inverseSurface.pressed(inversePrimary))
                        for (image in listOf(Color.Black, Color.White)) {
                            val page = pageBackdrop().compositeOver(image)
                            check(onBackground, page)
                            check(onSurfaceVariant, page)
                            check(primary, page)
                            check(error, page)
                            check(outline, page, 3f)
                        }
                        for ((text, fill) in listOf(
                            onPrimary to primary,
                            onSecondary to secondary,
                            onTertiary to tertiary,
                            onError to error,
                            onPrimaryContainer to primaryContainer,
                            onSecondaryContainer to secondaryContainer,
                            onTertiaryContainer to tertiaryContainer,
                            onErrorContainer to errorContainer,
                        )) {
                            check(text, fill)
                            check(text, fill.pressed(text))
                        }
                        for (panel in listOf(
                            surface,
                            surfaceContainer,
                            surfaceContainerHigh,
                            surfaceContainerHighest,
                        )) {
                            check(primary, panel)
                            check(error, panel)
                            check(onSurface, panel)
                            check(onSurfaceVariant, panel)
                            check(outline, panel, 3f)
                        }
                    }
                    val hidden = palette.forSession(true)
                    assertTrue(hidden.wallpaperHidden)
                    assertSame(scheme, hidden.componentScheme)
                    assertEquals(palette, hidden.forSession(false))
                    with(palette) {
                        for (fill in listOf(accentGradientStart, accentGradientMiddle, accentGradientEnd)) {
                            check(accentGradientContentColor, fill)
                            check(accentGradientContentColor, fill.pressed(accentGradientContentColor))
                        }
                    }
                    if (preset == PalettePreset.CUSTOM) continue
                    val identity = requireNotNull(ModernThemeDefinitions.find(preset.artworkPreset)).artworkIdentity
                    val chrome = requireNotNull(resolveModernLibraryChrome(palette, identity))
                    if (source != PaletteSource.MATCH_THEME) {
                        if (reference == null) reference = chrome.colors()
                        assertEquals(reference, chrome.colors(), label)
                    }
                    if (source == PaletteSource.MONOCHROME) {
                        chrome.colors().forEach {
                            assertEquals(it.red, it.green, label)
                            assertEquals(it.green, it.blue, label)
                        }
                    }
                    with(chrome) {
                        for (fill in listOf(selectedStart, selectedEnd)) {
                            minimumActive = minOf(minimumActive, check(selectedContent, fill))
                            check(selectedContent, selectedContent.copy(alpha = 0.12f).compositeOver(fill))
                            check(selectedBorder, fill, 3f)
                        }
                        for (fill in listOf(surfaceStart, surfaceEnd)) {
                            for (text in listOf(content, contentMuted, titleColor, headerSubtitleColor)) {
                                minimumPanel = minOf(minimumPanel, check(text, fill))
                                check(text, fill.pressed(text))
                            }
                            check(border, fill, 3f)
                            check(focusBorder, fill, 3f)
                        }
                    }
                }
            }
        }
        println("Minimum contrast: active=$minimumActive panel=$minimumPanel banners=$minimumBanner")
    }
}
