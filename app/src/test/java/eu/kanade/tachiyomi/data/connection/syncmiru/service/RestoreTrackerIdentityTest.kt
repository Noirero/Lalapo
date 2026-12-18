package eu.kanade.tachiyomi.data.connection.syncmiru.service

import eu.kanade.tachiyomi.data.backup.models.BackupTracking
import eu.kanade.tachiyomi.data.backup.restore.restorers.matchesBackupLink
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RestoreTrackerIdentityTest {
    @Test
    fun `only a known matching media and library entry can import progress`() {
        val backup = BackupTracking(syncId = 2, libraryId = 25, mediaId = 10, lastEpisodeSeen = 8f)
        val local = backup.getTrackImpl().copy(id = 1, animeId = 3, lastEpisodeSeen = 2.0)

        assertTrue(local.matchesBackupLink(backup.getTrackImpl()))
        assertFalse(local.matchesBackupLink(backup.copy(mediaId = 11).getTrackImpl()))
        assertFalse(local.matchesBackupLink(backup.copy(libraryId = 26).getTrackImpl()))
        assertFalse(local.matchesBackupLink(backup.copy(libraryId = 0).getTrackImpl()))
        assertFalse(local.matchesBackupLink(backup.copy(syncId = 7).getTrackImpl()))
        assertFalse(local.copy(remoteId = 0).matchesBackupLink(backup.copy(mediaId = 0).getTrackImpl()))
        assertTrue(local.copy(libraryId = null).matchesBackupLink(backup.copy(libraryId = 0).getTrackImpl()))
    }
}
