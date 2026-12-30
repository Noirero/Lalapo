package eu.kanade.tachiyomi.data.backup.restore.restorers

import eu.kanade.domain.ui.ThemeKeys
import eu.kanade.domain.ui.model.DesignStyle
import eu.kanade.domain.ui.model.ModernThemePreset
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.BooleanPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue

/** Only app preferences pass through this boundary. A partial restore must not reset omitted fields. */
internal fun restoreThemeChoices(
    backup: List<BackupPreference>,
    current: Map<String, *>,
): List<BackupPreference> = with(ThemeKeys) {
    val incoming = backup.filter { it.key in all }.associateBy { it.key }
    val result = backup.filterNot { it.key in all || it.key == initialDefault }.toMutableList()
    if (incoming.isEmpty()) return result
    val fresh = current[initialDefault] == true
    val identifiers = setOf(MODE, CLASSIC, STYLE, PRESET, VISUAL, PALETTE, DETAILS)
    fun put(key: String, text: String) {
        result += BackupPreference(key, StringPreferenceValue(text))
    }

    for ((key, entry) in incoming) {
        if (key == LEGACY) continue
        // A backup can request a reselect notice, never clear the local wallpaper or its marker.
        if (key == WALLPAPER_EXPECTED && current[key] == true) continue
        if (key in identifiers && current[key] is String && !valid(key, current[key])) continue
        val raw = when (val value = entry.value) {
            is StringPreferenceValue -> value.value
            is BooleanPreferenceValue -> value.value
            else -> continue
        }
        if (valid(key, raw)) {
            result += entry
        } else if (key !in current && raw is String && key in identifiers) {
            // Preserve future identifiers for round trips, but never displace a local choice with one.
            result += entry
        }
    }

    val legacy = (incoming[LEGACY]?.value as? BooleanPreferenceValue)?.value
    val style = (result.find { it.key == STYLE }?.value as? StringPreferenceValue)?.value
    val preset = (result.find { it.key == PRESET }?.value as? StringPreferenceValue)?.value
    val useLegacy = STYLE !in incoming && (STYLE !in current || fresh)
    if (useLegacy && legacy != null) {
        put(STYLE, if (legacy) DesignStyle.MODERN.name else DesignStyle.CLASSIC.name)
        if (legacy && PRESET !in incoming && PRESET !in current) put(PRESET, ModernThemePreset.LALAPO.name)
    } else if (fresh && STYLE !in incoming && VISUAL !in incoming && result.any { it.key == CLASSIC }) {
        // Classic was the implicit style when an older backup only recorded its theme.
        put(STYLE, DesignStyle.CLASSIC.name)
    }
    // Old backups have no v2 selector. Explicit Modern in that format means the old renderer.
    if ((style == DesignStyle.MODERN.name || (useLegacy && legacy == true)) && VISUAL !in incoming &&
        (fresh || valid(PRESET, preset)) &&
        valid(VISUAL, current[VISUAL])
    ) {
        put(VISUAL, PREVIOUS)
    }
    if (fresh && result.any { it.key == STYLE || it.key == VISUAL || it.key == PALETTE }) {
        result += BackupPreference(initialDefault, BooleanPreferenceValue(false))
    }
    result
}
