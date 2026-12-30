package mihon.core.migration.migrations

import eu.kanade.domain.ui.ThemeKeys
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.DesignStyle
import eu.kanade.domain.ui.model.ModernThemePreset
import eu.kanade.domain.ui.model.ThemeMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference
import tachiyomi.core.common.preference.Preference

class ModernAppearanceMigrationTest {

    @Test
    fun `only a verified installation without prior state gets new Modern exactly once`() {
        val empty = emptyMap<String, Any>()
        val fresh = ThemeKeys.initialTheme(empty, 100, 100)
        assertEquals("details.compact", fresh[ThemeKeys.DETAILS])
        assertEquals("MODERN", fresh[ThemeKeys.STYLE])
        assertEquals("modern.lalapo", fresh[ThemeKeys.VISUAL])
        assertTrue(ThemeKeys.initialTheme(fresh, 100, 100).isEmpty())
        assertTrue(ThemeKeys.initialTheme(empty, 0, 0).isEmpty())
        assertTrue(ThemeKeys.initialTheme(empty, 100, 150).isEmpty())
        for (evidence in listOf(
            "last_version_code" to 111,
            Preference.appStateKey("last_version_code") to 142,
            Preference.appStateKey("onboarding_complete") to true,
            ThemeKeys.DETAILS to "details.expressive",
            ThemeKeys.DETAILS to "future",
        )) {
            assertTrue(ThemeKeys.initialTheme(mapOf(evidence), 100, 100).isEmpty())
        }
    }

    @Test
    fun `upgrade retains every active deprecated and unknown selection and inactive colors`() {
        assertEquals(21, AppTheme.entries.count { it.titleRes != null })
        assertEquals(
            listOf("DARK_BLUE", "HOT_PINK", "BLUE"),
            AppTheme.entries.filter {
                it.titleRes == null
            }.map { it.name },
        )
        val fixtures = buildList {
            ThemeMode.entries.forEach { add(ThemeKeys.MODE to it.name) }
            AppTheme.entries.forEach { add(ThemeKeys.CLASSIC to it.name) }
            ModernThemePreset.entries.forEach { add(ThemeKeys.PRESET to it.name) }
            listOf(ThemeKeys.STYLE, ThemeKeys.PRESET, ThemeKeys.CLASSIC, ThemeKeys.VISUAL, ThemeKeys.PALETTE).forEach {
                add(it to "UNKNOWN")
            }
            add(ThemeKeys.PRIMARY to "#AB1234")
            add(ThemeKeys.SECONDARY to "")
            add(ThemeKeys.TERTIARY to "#cafe00")
        }
        for (entry in fixtures + listOf(ThemeKeys.AMOLED to true, ThemeKeys.AMOLED to false)) {
            val before = mapOf(entry)
            val once = before + ThemeKeys.initialTheme(before, 100, 100)
            assertEquals(before, once)
            assertEquals(once, once + ThemeKeys.initialTheme(once, 100, 200))
        }
    }

    @Test
    fun `legacy retries respect either explicit style and every previously saved Modern preset`() {
        for (enabled in listOf(false, true)) {
            for (explicit in DesignStyle.entries + null) {
                for (saved in ModernThemePreset.entries) {
                    val legacy = InMemoryPreference(ThemeKeys.LEGACY, enabled, false)
                    val style = InMemoryPreference(ThemeKeys.STYLE, explicit, DesignStyle.CLASSIC)
                    val preset = InMemoryPreference(ThemeKeys.PRESET, saved, ModernThemePreset.LALAPO)
                    repeat(2) {
                        migrateLegacyModernAppearance(legacy, style, preset)
                        assertFalse(legacy.isSet())
                        assertEquals(explicit ?: if (enabled) DesignStyle.MODERN else DesignStyle.CLASSIC, style.get())
                        assertEquals(saved, preset.get())
                    }
                }
            }
        }
    }

    @Test
    fun `legacy false becomes Classic without selecting a Modern preset`() {
        val legacy = InMemoryPreference("pref_modern_appearance", false, false)
        val style = stylePreference()
        val preset = presetPreference()

        migrateLegacyModernAppearance(legacy, style, preset)

        assertEquals(DesignStyle.CLASSIC, style.get())
        assertFalse(legacy.isSet())
        assertFalse(preset.isSet())
    }

    @Test
    fun `legacy true becomes Modern Lalapo and preserves Classic theme`() {
        val legacy = InMemoryPreference("pref_modern_appearance", true, false)
        val style = stylePreference()
        val preset = presetPreference()
        val classic = InMemoryPreference("pref_app_theme", AppTheme.CATPPUCCIN, AppTheme.DEFAULT)

        migrateLegacyModernAppearance(legacy, style, preset)

        assertEquals(DesignStyle.MODERN, style.get())
        assertEquals(ModernThemePreset.LALAPO, preset.get())
        assertTrue(preset.isSet())
        assertEquals(AppTheme.CATPPUCCIN, classic.get())
        assertFalse(legacy.isSet())
    }

    @Test
    fun `absent legacy key retains existing defaults`() {
        val legacy = InMemoryPreference<Boolean>("pref_modern_appearance", null, false)
        val style = stylePreference()
        val preset = presetPreference()

        migrateLegacyModernAppearance(legacy, style, preset)

        assertEquals(DesignStyle.CLASSIC, style.get())
        assertEquals(ModernThemePreset.LALAPO, preset.get())
        assertFalse(style.isSet())
        assertFalse(preset.isSet())
    }

    @Test
    fun `migration is idempotent and never overrides explicit new selections`() {
        val legacy = InMemoryPreference("pref_modern_appearance", true, false)
        val style = stylePreference()
        val preset = presetPreference()

        migrateLegacyModernAppearance(legacy, style, preset)
        style.set(DesignStyle.CLASSIC)
        preset.set(ModernThemePreset.VIOLET)
        migrateLegacyModernAppearance(legacy, style, preset)

        assertEquals(DesignStyle.CLASSIC, style.get())
        assertEquals(ModernThemePreset.VIOLET, preset.get())

        val staleLegacy = InMemoryPreference("pref_modern_appearance", true, false)
        migrateLegacyModernAppearance(staleLegacy, style, preset)
        assertEquals(DesignStyle.CLASSIC, style.get())
        assertEquals(ModernThemePreset.VIOLET, preset.get())
    }

    @Test
    fun `Classic and Modern selections are orthogonal`() {
        val classic = InMemoryPreference("pref_app_theme", AppTheme.CATPPUCCIN, AppTheme.DEFAULT)
        val style = stylePreference()
        val preset = presetPreference()
        classic.set(AppTheme.CATPPUCCIN)
        preset.set(ModernThemePreset.LALAPO)

        style.set(DesignStyle.MODERN)
        style.set(DesignStyle.CLASSIC)

        assertEquals(AppTheme.CATPPUCCIN, classic.get())
        assertEquals(ModernThemePreset.LALAPO, preset.get())
    }

    private fun stylePreference() =
        InMemoryPreference<DesignStyle>("pref_design_style", null, DesignStyle.CLASSIC)

    private fun presetPreference() =
        InMemoryPreference<ModernThemePreset>("pref_modern_theme_preset", null, ModernThemePreset.LALAPO)
}
