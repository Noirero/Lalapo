package eu.kanade.tachiyomi.data.connection.syncmiru.service

import eu.kanade.domain.connection.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import io.mockk.every
import io.mockk.mockk
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncCategoryMembershipTest {
    private val service = object : SyncService(
        mockk(),
        Json,
        mockk<SyncPreferences> { every { uniqueDeviceID() } returns "device" },
    ) {
        override suspend fun doSync(syncData: SyncData): Backup? = error("Not used")

        fun merge(local: Backup, remote: Backup): Backup =
            checkNotNull(mergeSyncData(SyncData(backup = local), SyncData(backup = remote)).backup)
    }

    @Test
    fun `same order on different devices resolves to two memberships regardless of merge direction`() {
        val x = Backup(
            backupAnime = listOf(BackupAnime(1, "/x", categories = listOf(0))),
            backupCategories = listOf(BackupCategory("X")),
        )
        val y = Backup(
            backupAnime = listOf(BackupAnime(1, "/y", categories = listOf(0))),
            backupCategories = listOf(BackupCategory("Y")),
        )
        for (result in listOf(service.merge(x, y), service.merge(y, x))) {
            val byOrder = result.backupCategories.associate { it.order to it.name }
            assertEquals(2, byOrder.size)
            assertEquals(
                mapOf("/x" to "X", "/y" to "Y"),
                result.backupAnime.associate { it.url to byOrder.getValue(it.categories.single()) },
            )
        }
        val invalid = x.copy(backupCategories = x.backupCategories + y.backupCategories)
        assertThrows(IllegalArgumentException::class.java) { service.merge(invalid, y) }
    }

    @Test
    fun `explicit clearing survives serialization but old or excluded fields preserve membership`() {
        val existing = Backup(
            backupAnime = listOf(BackupAnime(1, "/x", categories = listOf(0))),
            backupCategories = listOf(BackupCategory("X")),
        )
        val withoutMembership = Backup(backupAnime = listOf(BackupAnime(1, "/x", version = 1)))
        assertEquals(listOf(0L), service.merge(withoutMembership, existing).backupAnime.single().categories)

        val cleared = withoutMembership.copy(
            backupAnime = withoutMembership.backupAnime.map { it.copy(categoryMembershipComplete = true) },
        )
        val result = service.merge(cleared, existing)
        val decoded = ProtoBuf.decodeFromByteArray(
            Backup.serializer(),
            ProtoBuf.encodeToByteArray(Backup.serializer(), result),
        )
        assertTrue(decoded.backupAnime.single().categoryMembershipComplete)
        assertTrue(decoded.backupAnime.single().categories.isEmpty())
    }
}
