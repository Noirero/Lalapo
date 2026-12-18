package eu.kanade.tachiyomi.data.connection.syncmiru.service

import eu.kanade.domain.connection.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncYomiTest {
    private val local = SyncData(backup = Backup(backupAnime = listOf(BackupAnime(1, "/local"))))
    private val remote = Backup(backupAnime = listOf(BackupAnime(1, "/remote")))
    private val calls = mutableListOf<Request>()

    private suspend fun sync(get: Int, put: Int, bytes: ByteArray): Backup {
        calls.clear()
        val prefs = mockk<SyncPreferences>()
        every { prefs.clientHost.get() } returns "https://example.org"
        every { prefs.clientAPIKey.get() } returns "test"
        every { prefs.uniqueDeviceID() } returns "local"
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            calls += chain.request()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(if (chain.request().method == "GET") get else put)
                .message("test")
                .header("ETag", "v1")
                .body(bytes.toResponseBody())
                .build()
        }.build()
        return SyncYomiSyncService(mockk(), Json, prefs, mockk(relaxed = true), client).doSync(local)
    }

    @Test
    fun `invalid or incomplete reads never upload`() = runTest {
        for (code in listOf(200, 304, 500)) {
            assertTrue(runCatching { sync(code, 200, byteArrayOf(-1)) }.isFailure)
            assertEquals(listOf("GET"), calls.map { it.method })
        }
    }

    @Test
    fun `only an accepted conditional write returns the merged snapshot`() = runTest {
        val bytes = ProtoBuf.encodeToByteArray(Backup.serializer(), remote)
        for (code in listOf(412, 500)) {
            assertTrue(runCatching { sync(200, code, bytes) }.isFailure)
            assertEquals("v1", calls.single { it.method == "PUT" }.header("If-Match"))
        }
        assertEquals(setOf("/local", "/remote"), sync(200, 200, bytes).backupAnime.map { it.url }.toSet())
        assertEquals(local.backup, sync(404, 200, byteArrayOf()))
    }
}
