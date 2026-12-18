package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.create.creators.PreferenceBackupCreator
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.PreferenceStore

class DevicePreferencesTest {
    @Test
    fun `private settings do not opt in to exporting device identity`() {
        val store = mockk<PreferenceStore>()
        every { store.getAll() } returns mapOf("sync_etag" to "v1", "unique_device_id" to "A", "sync_interval" to 30)
        val creator = PreferenceBackupCreator(mockk(), store)
        for (includePrivate in listOf(false, true)) {
            assertEquals(listOf("sync_interval"), creator.createApp(includePrivate).map { it.key })
        }
    }
}
