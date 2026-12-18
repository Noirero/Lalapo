// AM (SYNC_YOMI) -->
package eu.kanade.tachiyomi.data.connection.syncmiru.service

import android.content.Context
import eu.kanade.domain.connection.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.connection.syncmiru.SyncNotifier
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.PUT
import eu.kanade.tachiyomi.network.await
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.CacheControl
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.util.concurrent.TimeUnit

class SyncYomiSyncService(
    context: Context,
    json: Json,
    syncPreferences: SyncPreferences,
    private val notifier: SyncNotifier,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) : SyncService(context, json, syncPreferences) {

    override suspend fun doSync(syncData: SyncData): Backup {
        val host = syncPreferences.clientHost.get()
        val key = syncPreferences.clientAPIKey.get()
        val url = "$host/api/sync/content"
        val headers = Headers.Builder().add("X-API-Token", key).build()
        notifier.showSyncProgress()

        // A previous upload's ETag does not prove that its contents were applied locally.
        val request = GET(url, headers = headers, cache = CacheControl.FORCE_NETWORK)
        val remote = client.newCall(request).await().use { response ->
            when (response.code) {
                404 -> null
                200 -> {
                    val etag = response.requireETag()
                    val bytes = response.body.bytes()
                    check(bytes.isNotEmpty()) { "SyncYomi returned an empty backup" }
                    ProtoBuf.decodeFromByteArray(Backup.serializer(), bytes) to etag
                }
                else -> error("SyncYomi download failed (HTTP ${response.code})")
            }
        }

        val merged = if (remote == null) syncData else mergeSyncData(syncData, SyncData(backup = remote.first))
        val backup = checkNotNull(merged.backup)
        val bytes = ProtoBuf.encodeToByteArray(Backup.serializer(), backup)
        check(bytes.isNotEmpty()) { "Cannot upload an empty backup" }
        val uploadHeaders = headers.newBuilder().apply {
            if (remote != null) add("If-Match", remote.second)
        }.build()
        val body = bytes.toRequestBody("application/octet-stream".toMediaType())
        currentCoroutineContext().ensureActive()
        check(host == syncPreferences.clientHost.get() && key == syncPreferences.clientAPIKey.get()) {
            "SyncYomi account changed during sync"
        }
        client.newCall(PUT(url, headers = uploadHeaders, body = body)).await().use { response ->
            check(response.code != 412) { "SyncYomi data changed. Sync again to merge the latest changes." }
            check(response.isSuccessful) { "SyncYomi upload failed (HTTP ${response.code})" }
            response.requireETag()
        }
        return backup
    }

    private fun Response.requireETag(): String {
        return checkNotNull(header("ETag")?.takeIf { it.isNotBlank() && it != "*" }) { "Missing SyncYomi ETag" }
    }
}
// <-- AM (SYNC_YOMI)
