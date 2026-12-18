package eu.kanade.domain.connection

import androidx.test.platform.app.InstrumentationRegistry
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import org.junit.Assert.assertEquals
import org.junit.Test
import tachiyomi.core.common.preference.AndroidPreferenceStore

class SyncOptionsTest {
    @Test
    fun historyChoiceSurvivesReopeningTheSelector() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("sync_selector_test", 0)
        fun reopen() = SyncPreferences(AndroidPreferenceStore(prefs))
        try {
            for (history in listOf(false, true)) {
                val settings = reopen().getSyncSettings().copy(animeHistory = history)
                reopen().setSyncSettings(settings)
                assertEquals(settings, reopen().getSyncSettings())
            }
        } finally {
            prefs.edit().clear().apply()
        }
    }

    @Test
    fun syncOmitsBackupOnlyChoices() {
        val entries = BackupOptions.libraryOptions + BackupOptions.settingsOptions
        assertEquals(
            setOf(BackupOptions::seenEntries, BackupOptions::extensionStores, BackupOptions::customButton),
            entries.filterNot { it.supportsSync }.map { it.getter }.toSet(),
        )
    }
}
