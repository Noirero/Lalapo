package eu.kanade.tachiyomi.data.backup

import eu.kanade.domain.ui.ThemeKeys
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.ModernThemePreset
import eu.kanade.presentation.theme.ModernCustomColors
import eu.kanade.presentation.theme.customColorHex
import eu.kanade.tachiyomi.data.backup.create.creators.PreferenceBackupCreator
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.BooleanPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue
import eu.kanade.tachiyomi.data.backup.restore.restorers.PreferenceRestorer
import eu.kanade.tachiyomi.data.backup.restore.restorers.restoreThemeChoices
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference
import tachiyomi.core.common.preference.PreferenceStore

class ThemePreferencesTest {
    private val fresh = ThemeKeys.initialTheme(emptyMap<String, Any>(), 1, 1) + (ThemeKeys.initialDefault to true)

    private val previous = mapOf(
        "pref_theme_mode_key" to "SYSTEM",
        "pref_theme_dark_amoled_key" to true,
        "pref_app_theme" to "MONOCHROME",
        "pref_design_style" to "MODERN",
        "pref_modern_theme_preset" to "CUSTOM",
        "pref_modern_custom_primary" to "#aBCd01",
        "pref_modern_custom_secondary_override" to "",
        "pref_modern_custom_tertiary_override" to "#902143",
    )

    private fun export(values: Map<String, Any>): List<BackupPreference> {
        val store = mockk<PreferenceStore>()
        every { store.getAll() } returns values
        return PreferenceBackupCreator(mockk(), store).createApp(false)
    }

    private fun values(entries: List<BackupPreference>) = entries.associate { (key, value) ->
        key to when (value) {
            is StringPreferenceValue -> value.value
            is BooleanPreferenceValue -> value.value
            else -> error("Unexpected theme preference type for $key")
        }
    }

    @Test
    fun `details layout round trips independently and partial backups preserve local choices`() {
        for (value in listOf("details.compact", "details.expressive", "previous")) {
            val chosen = mapOf(ThemeKeys.DETAILS to value)
            assertEquals(chosen, values(restoreThemeChoices(export(chosen), fresh)))
            assertFalse(ThemeKeys.DETAILS in values(restoreThemeChoices(export(previous), chosen)))
            val future = mapOf(ThemeKeys.DETAILS to "future")
            assertTrue(restoreThemeChoices(export(future), chosen).isEmpty())
            assertTrue(restoreThemeChoices(export(chosen), future).isEmpty())
        }
    }

    @Test
    fun `wallpaper backup carries choices and reselect hint but cannot remove a local revision`() {
        val choices = mapOf(
            ThemeKeys.VISUAL to "modern.custom",
            ThemeKeys.ACCENT to "#DD1122",
            ThemeKeys.PALETTE to "palette.monochrome",
            ThemeKeys.WALLPAPER_EXPECTED to true,
            ThemeKeys.WALLPAPER_SYNC to false,
            ThemeKeys.WALLPAPER_INTENSITY to "VIVID",
        )
        val backup = export(choices)
        assertEquals(choices, values(backup))
        val restored = values(restoreThemeChoices(backup, emptyMap<String, Any>()))
        assertEquals(choices, restored)
        val withoutImage = export(mapOf(ThemeKeys.WALLPAPER_EXPECTED to false))
        assertTrue(restoreThemeChoices(withoutImage, choices).isEmpty())
        val invalid = export(mapOf(ThemeKeys.WALLPAPER_INTENSITY to "future", ThemeKeys.WALLPAPER_SYNC to "false"))
        assertTrue(restoreThemeChoices(invalid, choices).isEmpty())
    }

    @Test
    fun `new export preserves every old string and boolean for older readers and restores both sets`() = runTest {
        val both = previous + mapOf(
            ThemeKeys.VISUAL to "modern.custom",
            ThemeKeys.ACCENT to "#BC1234",
            ThemeKeys.PALETTE to "palette.blood_eclipse",
        )
        val backup = export(both + (ThemeKeys.initialDefault to false))
        assertEquals(both, values(backup))
        assertEquals(previous, values(backup).filterKeys { it in previous })

        val store = mockk<PreferenceStore>()
        val strings = both.keys.associateWith { InMemoryPreference<String>(it, null, "") }
        val amoled = InMemoryPreference<Boolean>(ThemeKeys.AMOLED, null, false)
        every { store.getAll() } returns emptyMap<String, Any>()
        every { store.getString(any(), any()) } answers { strings.getValue(firstArg()) }
        every { store.getBoolean(ThemeKeys.AMOLED, any()) } returns amoled
        PreferenceRestorer(mockk(), mockk(), store).restoreAppValues(backup, null, strict = true)
        assertEquals(
            both,
            strings.filterValues { it.isSet() }.mapValues { it.value.get() } + (ThemeKeys.AMOLED to amoled.get()),
        )
    }

    @Test
    fun `old Custom restores over install default with exact manual and AUTO values and can be replayed`() {
        for (secondary in listOf("", "#0123AF")) {
            for (tertiary in listOf("", "#902143")) {
                val original = previous + mapOf(ThemeKeys.SECONDARY to secondary, ThemeKeys.TERTIARY to tertiary)
                val backup = export(original)
                val once = fresh + values(restoreThemeChoices(backup, fresh))
                assertEquals(ThemeKeys.PREVIOUS, once[ThemeKeys.VISUAL])
                assertEquals(original, once.filterKeys { it in original })
                assertEquals(once, once + values(restoreThemeChoices(backup, once)))
                val colors = ModernCustomColors.fromStored(
                    once[ThemeKeys.PRIMARY] as String,
                    once[ThemeKeys.SECONDARY] as String,
                    once[ThemeKeys.TERTIARY] as String,
                )
                assertEquals("#ABCD01", customColorHex(colors.primary))
                if (secondary.isEmpty()) {
                    assertNull(
                        colors.secondaryOverride,
                    )
                } else {
                    assertEquals(secondary, customColorHex(colors.secondary))
                }
                if (tertiary.isEmpty()) {
                    assertNull(
                        colors.tertiaryOverride,
                    )
                } else {
                    assertEquals(tertiary, customColorHex(colors.tertiary))
                }
            }
        }
    }

    @Test
    fun `old Classic and Modern backups including deprecated choices retain their original renderer`() {
        for (theme in AppTheme.entries) {
            val backup = listOf(BackupPreference(ThemeKeys.CLASSIC, StringPreferenceValue(theme.name)))
            val restored = fresh + values(restoreThemeChoices(backup, fresh))
            assertEquals("CLASSIC", restored[ThemeKeys.STYLE])
            assertEquals(theme.name, restored[ThemeKeys.CLASSIC])
        }
        for (preset in ModernThemePreset.entries) {
            val backup = export(previous + (ThemeKeys.PRESET to preset.name))
            val restored = fresh + values(restoreThemeChoices(backup, fresh))
            assertEquals(ThemeKeys.PREVIOUS, restored[ThemeKeys.VISUAL])
            assertEquals(preset.name, restored[ThemeKeys.PRESET])
        }
    }

    @Test
    fun `legacy backups override install default only and cannot forge the local marker`() {
        for (enabled in listOf(true, false)) {
            val backup = listOf(
                BackupPreference(ThemeKeys.LEGACY, BooleanPreferenceValue(enabled)),
                BackupPreference(ThemeKeys.initialDefault, BooleanPreferenceValue(true)),
            )
            val restored = values(restoreThemeChoices(backup, fresh))
            assertEquals(if (enabled) "MODERN" else "CLASSIC", restored[ThemeKeys.STYLE])
            assertEquals(false, restored[ThemeKeys.initialDefault])
            if (enabled) assertEquals(ThemeKeys.PREVIOUS, restored[ThemeKeys.VISUAL])
            assertTrue(restoreThemeChoices(backup, previous).isEmpty())
        }
    }

    @Test
    fun `partial invalid and future values never clear an existing choice`() {
        val current = previous + mapOf(ThemeKeys.VISUAL to "modern.amber", ThemeKeys.PALETTE to "palette.sky")
        val partial = listOf(
            BackupPreference(ThemeKeys.PALETTE, StringPreferenceValue("unknown")),
            BackupPreference(ThemeKeys.AMOLED, StringPreferenceValue("false")),
            BackupPreference(ThemeKeys.SECONDARY, StringPreferenceValue("broken")),
            BackupPreference(ThemeKeys.PRIMARY, BooleanPreferenceValue(true)),
            BackupPreference(ThemeKeys.STYLE, StringPreferenceValue("MODERN")),
        )
        assertEquals(current, current + values(restoreThemeChoices(partial, current)))
        val future = mapOf(ThemeKeys.VISUAL to "future.unknown")
        assertEquals(future, values(restoreThemeChoices(export(future), emptyMap<String, Any>())))
        assertFalse(values(restoreThemeChoices(export(current), future)).containsKey(ThemeKeys.VISUAL))
        val paletteOnly = export(mapOf(ThemeKeys.PALETTE to "palette.monochrome"))
        assertEquals(
            mapOf(ThemeKeys.PALETTE to "palette.monochrome"),
            values(restoreThemeChoices(paletteOnly, current)),
        )
    }
}
