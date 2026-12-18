package eu.kanade.tachiyomi.data.download

import android.content.Context
import android.content.SharedPreferences
import eu.kanade.tachiyomi.data.download.model.Download
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.anime.interactor.GetAnime
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.episode.interactor.GetEpisode
import tachiyomi.domain.episode.model.Episode
import tachiyomi.domain.source.service.SourceManager

class DownloadStoreTest {
    @Test
    fun `restore retains rows for an unavailable extension and keeps one-off downloader choices`() = runTest {
        val context = mockk<Context>()
        val prefs = mockk<SharedPreferences>()
        every { context.getSharedPreferences("active_downloads", Context.MODE_PRIVATE) } returns prefs
        val explicit = DownloadObject(1L, 3L, 0, Download.Target.Internal, qualityKey = "saved-quality")
        every { prefs.all } returns mapOf(
            "4" to """{"animeId":1,"episodeId":4,"order":1}""",
            "3" to Json.encodeToString(explicit),
        )
        val anime = mockk<GetAnime>()
        coEvery { anime.await(1) } returns Anime.create().copy(id = 1L, source = 20L)
        val episode = mockk<GetEpisode>()
        coEvery { episode.await(3) } returns Episode.create().copy(id = 3L, animeId = 1L)
        coEvery { episode.await(4) } returns Episode.create().copy(id = 4L, animeId = 1L)
        val sources = mockk<SourceManager>()
        every { sources.getOrStub(20L) } returns mockk()

        repeat(2) {
            val rows = DownloadStore(context, sources, Json, anime, episode).restore()
            assertEquals(listOf(3L, 4L), rows.map { it.episode.id })
            assertEquals("saved-quality", rows.first().qualityKey)
            assertTrue(rows.first().target.usesInternal(externalDefault = true))
            assertTrue(rows.first().target.usesInternal(externalDefault = false))
            assertFalse(rows.last().target.usesInternal(externalDefault = true))
            assertTrue(rows.last().target.usesInternal(externalDefault = false))
            assertFalse(Download.Target.External.usesInternal(externalDefault = false))
        }
        verify(exactly = 0) { prefs.edit() }
    }
}
