package eu.kanade.domain.episode.interactor

import eu.kanade.domain.download.interactor.DeleteDownload
import io.mockk.coEvery
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.anime.repository.AnimeRepository
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.episode.model.Episode
import tachiyomi.domain.episode.repository.EpisodeRepository

class SetSeenStatusTest {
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
