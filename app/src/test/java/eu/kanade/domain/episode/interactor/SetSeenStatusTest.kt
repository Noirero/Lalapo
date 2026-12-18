package eu.kanade.domain.episode.interactor

import eu.kanade.domain.download.interactor.DeleteDownload
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.anime.repository.AnimeRepository
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.episode.model.Episode
import tachiyomi.domain.episode.repository.EpisodeRepository

class SetSeenStatusTest {
    @Test
    fun `failed writes and missing episodes are not successful actions`() = runTest {
        val repository = mockk<EpisodeRepository>()
        val delete = mockk<DeleteDownload>()
        val preferences = mockk<DownloadPreferences>()
        every { preferences.removeAfterMarkedAsSeen.get() } returns true
        val action = SetSeenStatus(preferences, delete, mockk(), repository)
        coEvery { repository.getEpisodeByAnimeId(1) } returns emptyList()
        coEvery { repository.getEpisodeByAnimeId(2) } throws IllegalStateException("read failed")
        coEvery { repository.updateAll(any()) } throws IllegalStateException("rollback")
        assertEquals(SetSeenStatus.Result.NoEpisodes, action.await(1L, true))
        assertFalse(action.await(2L, true).completed)
        assertFalse(action.await(true, Episode.create()).completed)
        coVerify(exactly = 0) { delete.awaitAll(any(), *anyVararg()) }
        assertTrue(action.await(true, Episode.create().copy(seen = true)).completed)
        coVerify(exactly = 1) { repository.updateAll(any()) }
    }

    @Test
    fun `automatic deletion sees the committed status and original bookmark`() = runTest {
        val anime = Anime.create()
        val episode = Episode.create().copy(animeId = anime.id, bookmark = true)
        val preferences = mockk<DownloadPreferences>()
        every { preferences.removeAfterMarkedAsSeen.get() } returns true
        val animeRepository = mockk<AnimeRepository>()
        coEvery { animeRepository.getAnimeById(anime.id) } returns anime
        val episodes = mockk<EpisodeRepository>(relaxed = true)
        val delete = mockk<DeleteDownload>(relaxed = true)

        SetSeenStatus(preferences, delete, animeRepository, episodes).await(true, episode)

        coVerifyOrder {
            episodes.updateAll(any())
            delete.awaitAll(anime, episode.copy(seen = true))
        }
    }
}
