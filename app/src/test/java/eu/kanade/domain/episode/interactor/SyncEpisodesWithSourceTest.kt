package eu.kanade.domain.episode.interactor

import eu.kanade.tachiyomi.animesource.model.SEpisode
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.episode.model.Episode
import tachiyomi.domain.episode.model.EpisodeUpdate
import tachiyomi.domain.episode.repository.EpisodeRepository
import tachiyomi.domain.library.service.LibraryPreferences

class SyncEpisodesWithSourceTest {
    @Test
    fun `changed URL writes metadata to the same row without replaying old watch state`() = runTest {
        val repository = mockk<EpisodeRepository>()
        val old = Episode.create().copy(id = 5, animeId = 1, url = "old", episodeNumber = 7.0, lastSecondSeen = 123)
        coEvery { repository.getEpisodeByAnimeId(1) } returns listOf(old)
        val updates = slot<List<EpisodeUpdate>>()
        coEvery { repository.reconcile(emptyList(), capture(updates), emptyList()) } returns emptyList()
        val preferences = mockk<LibraryPreferences>()
        every { preferences.markDuplicateSeenEpisodeAsSeen.get() } returns emptySet()
        val sync = SyncEpisodesWithSource(
            mockk(),
            mockk(relaxed = true),
            repository,
            mockk(),
            mockk(relaxed = true),
            mockk(relaxed = true),
            preferences,
        )
        val incoming = SEpisode.create().apply {
            name = "Episode 7"
            episode_number = 7f
            url = "new"
        }
        val result = sync.await(listOf(incoming), Anime.create().copy(id = 1, ogTitle = "Show"), mockk())
        assertTrue(result.isEmpty())
        val update = updates.captured.single()
        assertEquals(5L, update.id)
        assertEquals("new", update.url)
        assertNull(update.lastSecondSeen)
        assertNull(update.bookmark)
        assertNull(update.seen)
        assertNull(update.version)
    }

    @Test
    fun `match only one missing episode to one new URL of the same edition`() {
        val old = Episode.create().copy(id = 8, url = "old", episodeNumber = 7.0, scanlator = "sub")
        val new = old.copy(id = -1, url = "new")
        fun match(previous: List<Episode>, vararg incoming: Episode) = episodeReplacements(previous, incoming.toList())

        assertEquals(mapOf("new" to old), match(listOf(old), new))
        assertTrue(match(listOf(old), old, new).isEmpty())
        assertTrue(match(listOf(old), new, new.copy(url = "another")).isEmpty())
        assertTrue(match(listOf(old, old.copy(url = "another")), new).isEmpty())
        assertTrue(match(listOf(old), new.copy(scanlator = "dub")).isEmpty())
        for (special in listOf(0.0, -1.0, -2.0)) {
            assertTrue(match(listOf(old.copy(episodeNumber = special)), new.copy(episodeNumber = special)).isEmpty())
        }
    }

    @Test
    fun `a failed second read stops reconciliation before writes`() = runTest {
        val repository = mockk<EpisodeRepository>()
        val failure = IllegalStateException("read failed")
        coEvery { repository.getEpisodeByAnimeId(1) } throws failure
        val sync = SyncEpisodesWithSource(mockk(), mockk(), repository, mockk(), mockk(), mockk(), mockk())
        val result = runCatching { sync.await(listOf(SEpisode.create()), Anime.create().copy(id = 1), mockk()) }
        assertSame(failure, result.exceptionOrNull())
        coVerify(exactly = 0) { repository.reconcile(any(), any(), any()) }
    }
}
