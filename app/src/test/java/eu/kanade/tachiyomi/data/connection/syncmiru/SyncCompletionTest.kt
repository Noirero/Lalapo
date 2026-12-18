package eu.kanade.tachiyomi.data.connection.syncmiru

import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.connection.syncmiru.service.SyncData
import eu.kanade.tachiyomi.data.connection.syncmiru.service.SyncService
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncCompletionTest {
    private val a = BackupAnime(1, "/a", favorite = true)
    private val local = SyncData(backup = Backup(backupAnime = listOf(a)))
    private val merged = Backup(backupAnime = listOf(a, BackupAnime(1, "/b", favorite = true)))

    private fun provider(result: Backup?) = mockk<SyncService> {
        coEvery { doSync(local) } returns result
    }

    @Test
    fun `nonempty local library waits for both applications before completion`() = runTest {
        val events = mutableListOf<String>()
        val second = merged.copy(backupAnime = merged.backupAnime + BackupAnime(1, "/c"))
        syncProviders(
            listOf(provider(merged), provider(second)),
            local,
            apply = { events += it.backupAnime.joinToString { anime -> anime.url } },
            complete = { events += "done" },
        )
        assertEquals(listOf("/a, /b", "/a, /b, /c", "done"), events)
    }

    @Test
    fun `rejection partial restore and cancellation leave timestamp untouched`() = runTest {
        var completed = false
        for (result in listOf(null, merged)) {
            val outcome = runCatching {
                syncProviders(listOf(provider(result)), local, { error("partial restore") }, { completed = true })
            }
            assertTrue(outcome.isFailure)
        }
        val started = CompletableDeferred<Unit>()
        val job = launch {
            syncProviders(
                listOf(provider(merged)),
                local,
                apply = {
                    started.complete(Unit)
                    kotlinx.coroutines.awaitCancellation()
                },
                complete = { completed = true },
            )
        }
        started.await()
        job.cancelAndJoin()
        assertFalse(completed)
    }
}
