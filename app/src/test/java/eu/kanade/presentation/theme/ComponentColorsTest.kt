package eu.kanade.presentation.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import eu.kanade.presentation.theme.colorscheme.MonetCompatColorScheme
import eu.kanade.presentation.theme.palette.PalettePreset
import eu.kanade.presentation.theme.palette.PaletteSource
import eu.kanade.presentation.theme.palette.contrastOn
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.security.MessageDigest

class ComponentColorsTest {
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
