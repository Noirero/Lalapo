package eu.kanade.tachiyomi.data.track.simkl

import eu.kanade.tachiyomi.data.database.models.TrackImpl
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SimklRatingTest {
    @Test
    fun `rating and removal send no progress requests`() = runTest {
        val paths = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            paths += chain.request().url.encodedPath
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(201)
                .message("Created")
                .body("""{"added":{"shows":1},"deleted":{"shows":1}}""".toResponseBody())
                .build()
        }.build()
        val api = SimklApi(client, Json, mockk())
        val track = TrackImpl().apply {
            tracking_url = "/anime/42"
            remote_id = 42
            last_episode_seen = 3.0
            score = 8.0
        }
        api.updateRating(track)
        track.score = 0.0
        api.updateRating(track)
        assertEquals(listOf("/sync/ratings", "/sync/ratings/remove"), paths)
    }
}
