package eu.kanade.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import eu.kanade.domain.ui.model.DesignStyle
import eu.kanade.domain.ui.model.ModernThemePreset
import eu.kanade.presentation.theme.colorscheme.BaseColorScheme
import eu.kanade.presentation.theme.colorscheme.CatppuccinColorScheme
import eu.kanade.presentation.theme.colorscheme.CloudflareColorScheme
import eu.kanade.presentation.theme.colorscheme.CottoncandyColorScheme
import eu.kanade.presentation.theme.colorscheme.DoomColorScheme
import eu.kanade.presentation.theme.colorscheme.GreenAppleColorScheme
import eu.kanade.presentation.theme.colorscheme.LavenderColorScheme
import eu.kanade.presentation.theme.colorscheme.MatrixColorScheme
import eu.kanade.presentation.theme.colorscheme.MidnightDuskColorScheme
import eu.kanade.presentation.theme.colorscheme.MochaColorScheme
import eu.kanade.presentation.theme.colorscheme.MonetCompatColorScheme
import eu.kanade.presentation.theme.colorscheme.MonochromeColorScheme
import eu.kanade.presentation.theme.colorscheme.NordColorScheme
import eu.kanade.presentation.theme.colorscheme.SapphireColorScheme
import eu.kanade.presentation.theme.colorscheme.StrawberryColorScheme
import eu.kanade.presentation.theme.colorscheme.TachiyomiColorScheme
import eu.kanade.presentation.theme.colorscheme.TakoColorScheme
import eu.kanade.presentation.theme.colorscheme.TealTurqoiseColorScheme
import eu.kanade.presentation.theme.colorscheme.TidalWaveColorScheme
import eu.kanade.presentation.theme.colorscheme.TokyoNightColorScheme
import eu.kanade.presentation.theme.colorscheme.YinYangColorScheme
import eu.kanade.presentation.theme.colorscheme.YotsubaColorScheme
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.security.MessageDigest

class ModernVisualPaletteTest {

    @Test
    fun `standard palette is a no-op`() {
        val palette = resolveModernVisualPalette(
            colorScheme = TachiyomiColorScheme.lightScheme,
            enabled = false,
        )

        assertEquals(ModernVisualPalette.Standard, palette)
        assertEquals(Color.Unspecified, palette.backgroundGradientStart)
        assertEquals(Color.Transparent, palette.borderHighlight)
        assertEquals(Color.Transparent, palette.glow)
    }

    @Test
    fun `modern roles preserve every existing static color scheme`() {
        staticColorSchemes().forEach { scheme ->
            val snapshot = scheme.authoritySnapshot()
            val palette = resolveModernVisualPalette(
                colorScheme = scheme,
                enabled = true,
            )

            assertEquals(snapshot, scheme.authoritySnapshot())
            assertTrue(palette.isModern)
            assertNotEquals(Color.Unspecified, palette.backgroundGradientStart)
            assertNotEquals(Color.Unspecified, palette.surfaceGradientStart)
            assertReadableGradients(scheme, palette)
        }
    }

    @Test
    fun `amoled foundation remains owned by the existing theme engine`() {
        val scheme = TachiyomiColorScheme.getColorScheme(
            isDark = true,
            isAmoled = true,
            overrideDarkSurfaceContainers = true,
        )
        val snapshot = scheme.authoritySnapshot()

        resolveModernVisualPalette(
            colorScheme = scheme,
            enabled = true,
        )

        assertEquals(snapshot, scheme.authoritySnapshot())
        assertEquals(Color.Black, scheme.background)
        assertEquals(Color.Black, scheme.surface)
    }

    @Test
    fun `cinematic accent override stays local and Standard mode ignores it`() {
        val scheme = TachiyomiColorScheme.lightScheme
        val snapshot = scheme.authoritySnapshot()
        val modernPalette = resolveModernVisualPalette(
            colorScheme = scheme,
            enabled = true,
        )
        val cinematicAccent = CinematicAccentPalette(
            accentGradientStart = Color(0xFF4A3AA3),
            accentGradientMiddle = Color(0xFF6D4CB4),
            accentGradientEnd = Color(0xFF8B5BB8),
            activeGradientStart = Color(0xFF4A3AA3),
            activeGradientEnd = Color(0xFF6D4CB4),
            borderHighlight = Color(0xFFB8A7F0),
            glow = Color(0x336D4CB4),
            accentGradientContentColor = Color.White,
        )

        assertEquals(cinematicAccent, modernPalette.resolveAccentPalette(cinematicAccent))
        assertEquals(
            CinematicAccentPalette.Standard,
            ModernVisualPalette.Standard.resolveAccentPalette(cinematicAccent),
        )
        assertEquals(snapshot, scheme.authoritySnapshot())
    }

    @Test
    fun `dynamic color schemes can derive readable modern roles`() {
        listOf(false, true).forEach { dark ->
            val scheme = MonetCompatColorScheme.generateColorSchemeFromSeed(
                seed = Color(0xFF6750A4),
                dark = dark,
            )
            val snapshot = scheme.authoritySnapshot()
            val palette = resolveModernVisualPalette(
                colorScheme = scheme,
                enabled = true,
            )

            assertEquals(snapshot, scheme.authoritySnapshot())
            assertReadableGradients(scheme, palette)
        }
    }

    private fun ColorScheme.authoritySnapshot(): List<Color> = listOf(
        primary,
        onPrimary,
        primaryContainer,
        onPrimaryContainer,
        secondary,
        onSecondary,
        secondaryContainer,
        onSecondaryContainer,
        tertiary,
        onTertiary,
        tertiaryContainer,
        onTertiaryContainer,
        background,
        onBackground,
        surface,
        onSurface,
        surfaceVariant,
        onSurfaceVariant,
        surfaceContainerLowest,
        surfaceContainerLow,
        surfaceContainer,
        surfaceContainerHigh,
        surfaceContainerHighest,
        outline,
        outlineVariant,
    )

    private fun staticColorSchemes() = classicThemes().flatMap { listOf(it.lightScheme, it.darkScheme) }

    private fun classicThemes(): List<BaseColorScheme> = listOf(
        TachiyomiColorScheme,
        CatppuccinColorScheme,
        CloudflareColorScheme,
        CottoncandyColorScheme,
        DoomColorScheme,
        GreenAppleColorScheme,
        LavenderColorScheme,
        MatrixColorScheme,
        MidnightDuskColorScheme,
        MochaColorScheme,
        MonochromeColorScheme,
        NordColorScheme,
        SapphireColorScheme,
        StrawberryColorScheme,
        TakoColorScheme,
        TealTurqoiseColorScheme,
        TidalWaveColorScheme,
        TokyoNightColorScheme,
        YinYangColorScheme,
        YotsubaColorScheme,
    )

    // Packed Color values from beta 5262efe2. Include every Material role, even the unused fixed roles.
    @Test
    fun `existing resolver outputs stay identical in light dark and amoled`() {
        val classic = MessageDigest.getInstance("SHA-256")
        val modern = MessageDigest.getInstance("SHA-256")
        val monet = MonetCompatColorScheme(Color(0xFF6750A4))
        val custom = ModernCustomColors.fromStored("#512716", "#278D41", "#A37218")
        for ((dark, amoled) in listOf(false to false, true to false, true to true)) {
            // The three deprecated keys use the same default callback in TachiyomiTheme.
            for (theme in classicThemes() + monet + List(3) { TachiyomiColorScheme }) {
                val expected = theme.getColorScheme(dark, amoled, theme !== monet)
                val actual =
                    resolveDesignStyleColorScheme(DesignStyle.CLASSIC, ModernThemePreset.LALAPO, dark, amoled) {
                        expected
                    }
                assertTrue(actual === expected)
                classic.record(actual, ModernVisualPalette.Standard)
            }
            for (preset in ModernThemePreset.entries) {
                val scheme = resolveDesignStyleColorScheme(DesignStyle.MODERN, preset, dark, amoled, custom) {
                    error("Unexpected Classic lookup")
                }
                val definition = ModernThemeDefinitions.find(preset) ?: ModernThemeDefinitions.custom(custom)
                modern.record(scheme, resolveModernVisualPalette(scheme, true, definition, amoled))
            }
        }
        assertEquals("6d3b8c6d387d4d1aec8ae572c467ddaf0aafc8e5402cb54be5e5e0d03fba7ddd", classic.digest().toHexString())
        assertEquals("f3e5e84af729072ffd354722a5225d12352032c407a5d72709391dbbe66b330b", modern.digest().toHexString())
    }

    private fun MessageDigest.record(scheme: ColorScheme, visual: ModernVisualPalette) {
        val roles = with(scheme) {
            authoritySnapshot() + listOf(
                surfaceDim, surfaceBright, inversePrimary, inverseSurface, inverseOnSurface,
                error, onError, errorContainer, onErrorContainer, surfaceTint, scrim,
                primaryFixed, primaryFixedDim, onPrimaryFixed, onPrimaryFixedVariant,
                secondaryFixed, secondaryFixedDim, onSecondaryFixed, onSecondaryFixedVariant,
                tertiaryFixed, tertiaryFixedDim, onTertiaryFixed, onTertiaryFixedVariant,
            )
        }
        val stops = with(visual) {
            listOf(
                backgroundGradientStart, backgroundGradientMiddle, backgroundGradientEnd,
                surfaceGradientStart, surfaceGradientMiddle, surfaceGradientEnd,
                accentGradientStart, accentGradientMiddle, accentGradientEnd,
                activeGradientStart, activeGradientEnd, borderHighlight, glow, accentGradientContentColor,
            )
        }
        (roles + stops).forEach { update(it.value.toHexString().toByteArray()) }
        update(visual.glassSurfaceAlpha.toBits().toHexString().toByteArray())
    }

    private fun assertReadableGradients(
        scheme: ColorScheme,
        palette: ModernVisualPalette,
    ) {
        assertContrast(
            foreground = palette.accentGradientContentColor,
            backgrounds = listOf(
                palette.accentGradientStart,
                palette.accentGradientMiddle,
                palette.accentGradientEnd,
            ),
        )
        assertContrast(
            foreground = palette.accentGradientContentColor,
            backgrounds = listOf(
                palette.activeGradientStart,
                palette.activeGradientEnd,
            ),
        )
        assertContrast(
            foreground = scheme.onBackground,
            backgrounds = listOf(
                palette.backgroundGradientStart,
                palette.backgroundGradientMiddle,
                palette.backgroundGradientEnd,
            ),
        )
        assertContrast(
            foreground = scheme.onSurface,
            backgrounds = listOf(
                palette.surfaceGradientStart,
                palette.surfaceGradientMiddle,
                palette.surfaceGradientEnd,
            ),
        )
    }

    private fun assertContrast(
        foreground: Color,
        backgrounds: List<Color>,
    ) {
        backgrounds.forEach { background ->
            val ratio = contrastRatio(foreground, background)
            assertTrue(ratio >= 4.5f, "contrast $ratio is below 4.5")
        }
    }

    private fun contrastRatio(
        first: Color,
        second: Color,
    ): Float {
        val lighter = maxOf(first.luminance(), second.luminance())
        val darker = minOf(first.luminance(), second.luminance())
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
