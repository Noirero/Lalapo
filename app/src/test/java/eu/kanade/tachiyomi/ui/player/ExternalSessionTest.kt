package eu.kanade.tachiyomi.ui.player

import eu.kanade.domain.source.interactor.GetIncognitoState
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.episode.model.Episode

class ExternalSessionTest {
    @Test
    fun `history needs matching ids and a public session at launch and return`() {
        val privacy = mockk<GetIncognitoState>()
        every { privacy.await(10L) } returns true
        every { privacy.await(20L) } returns false
        val anime = Anime.create().copy(id = 1, source = 20)
        val episode = Episode.create().copy(id = 2, animeId = 1)
        val session = ExternalSession(1, 2, privateAtLaunch = false)
        assertTrue(session.canRecordHistory(anime, episode, privacy))
        assertFalse(session.canRecordHistory(anime.copy(source = 10), episode, privacy))
        assertFalse(session.copy(privateAtLaunch = true).canRecordHistory(anime, episode, privacy))
        assertFalse(session.canRecordHistory(anime, episode.copy(id = 3), privacy))
        assertFalse(session.canRecordHistory(anime, episode.copy(animeId = 4), privacy))
    }

    @Test
    fun `global private playback never records delayed progress or completion after opting out`() {
        val anime = Anime.create().copy(id = 1, source = 20)
        val episode = Episode.create().copy(id = 2, animeId = 1)
        val session = ExternalSession(1, 2, privateAtLaunch = false)

        assertTrue(session.canRecordProgress(anime, episode, privateAtReturn = false))
        assertFalse(session.canRecordProgress(anime, episode, privateAtReturn = true))
        assertFalse(session.canRecordProgress(anime, episode.copy(id = 9), privateAtReturn = false))
        assertFalse(session.copy(privatePlayback = true).canRecordProgress(anime, episode, privateAtReturn = false))
        session.privatePlayback = true
        assertFalse(session.canRecordProgress(anime, episode, privateAtReturn = false))
        assertFalse(session.canRecordHistory(anime, episode, mockk()))

        // The extension-only preference still controls history through LAL-015.
        val extensionPrivate = ExternalSession(1, 2, privateAtLaunch = true)
        assertTrue(extensionPrivate.canRecordProgress(anime, episode, privateAtReturn = false))
        assertFalse(extensionPrivate.canRecordHistory(anime, episode, mockk()))
    }
}
