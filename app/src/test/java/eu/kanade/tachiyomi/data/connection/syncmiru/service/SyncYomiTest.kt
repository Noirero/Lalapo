package eu.kanade.tachiyomi.data.connection.syncmiru.service

import eu.kanade.domain.connection.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.BackupSourcePreferences
import eu.kanade.tachiyomi.data.backup.models.BooleanPreferenceValue
import eu.kanade.tachiyomi.data.connection.syncmiru.syncProviders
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
import tachiyomi.core.common.preference.Preference

class SyncYomiTest {
    private val local = SyncData(backup = Backup(backupAnime = listOf(BackupAnime(1, "/local"))))
    private val remote = Backup(backupAnime = listOf(BackupAnime(1, "/remote")))
    private val calls = mutableListOf<Request>()

    private fun service(get: Int, put: Int, bytes: ByteArray): SyncYomiSyncService {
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
        return SyncYomiSyncService(mockk(), Json, prefs, mockk(relaxed = true), client)
    }

    @Test
    fun `setting opt-outs only filter local apply and need no library changes`() = runTest {
        val regular = BackupPreference("sort", BooleanPreferenceValue(true))
        val private = BackupPreference(Preference.privateKey("account"), BooleanPreferenceValue(true))
        val existing = Backup(
            backupAnime = emptyList(),
            backupPreferences = listOf(regular, private),
            backupSourcePreferences = listOf(BackupSourcePreferences("source", listOf(regular, private))),
        )
        for (app in listOf(false, true)) {
            for (source in listOf(false, true)) {
                for (includePrivate in listOf(false, true)) {
                    val input = SyncData(
                        backup = Backup(backupAnime = emptyList()),
                        options = local.options.copy(
                            appSettings = app,
                            sourceSettings = source,
                            privateSettings = includePrivate,
                        ),
                    )
                    val applied = mutableListOf<Backup>()
                    val provider = service(200, 200, ProtoBuf.encodeToByteArray(Backup.serializer(), existing))
                    syncProviders(listOf(provider), input, { applied += it }, {})
                    val buffer = okio.Buffer()
                    checkNotNull(calls.last().body).writeTo(buffer)
                    val sent = ProtoBuf.decodeFromByteArray(Backup.serializer(), buffer.readByteArray())
                    assertEquals(existing.backupPreferences, sent.backupPreferences)
                    assertEquals(existing.backupSourcePreferences, sent.backupSourcePreferences)
                    val allowed = if (includePrivate) listOf(regular, private) else listOf(regular)
                    assertEquals(if (app) allowed else emptyList(), applied.single().backupPreferences)
                    assertEquals(
                        if (source) allowed else emptyList(),
                        applied.single().backupSourcePreferences.flatMap {
                            it.prefs
                        },
                    )
                }
            }
        }
    }

    private suspend fun sync(get: Int, put: Int, bytes: ByteArray): Backup {
        return service(get, put, bytes).doSync(local)
    }

    @Test
    fun `history opt-out preserves server history without importing it or changing the selector`() = runTest {
        val history = listOf(BackupHistory("/episode", 42))
        val existing = Backup(
            backupAnime = listOf(BackupAnime(1, "/local", history = history)),
            backupPreferences = listOf(BackupPreference("sync_anime_history", BooleanPreferenceValue(true))),
        )
        val input = local.copy(options = local.options.copy(animeHistory = false))
        val provider = service(200, 200, ProtoBuf.encodeToByteArray(Backup.serializer(), existing))
        val applied = mutableListOf<Backup>()
        syncProviders(listOf(provider), input, { applied += it }, {})
        val buffer = okio.Buffer()
        checkNotNull(calls.last().body).writeTo(buffer)
        val sent = ProtoBuf.decodeFromByteArray(Backup.serializer(), buffer.readByteArray())
        assertEquals(history, sent.backupAnime.single().history)
        assertTrue(applied.single().backupAnime.single().history.isEmpty())
        assertTrue(applied.single().backupPreferences.isEmpty())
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
