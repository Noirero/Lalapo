package tachiyomi.data.episode

import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.async.coroutines.awaitAsOne
import kotlinx.coroutines.runBlocking
import mihon.app.di.AppBindings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tachiyomi.data.anime.AnimeRepositoryImpl
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.episode.model.Episode
import tachiyomi.domain.episode.model.EpisodeUpdate
import java.util.Date

class EpisodeReconciliationTest {
    @Test
    fun urlUpdatePreservesHistoryAndProgressAcrossReopenAndFailedBatch() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("tachiyomi.animedb")
        var driver = AppBindings.providesSqlDriver(context)
        try {
            val db = AppBindings.providesDatabase(driver)
            val anime = AnimeRepositoryImpl(db).insertNetworkAnime(
                listOf(Anime.create().copy(ogTitle = "Series", url = "series", source = 1)),
            ).single()
            val repo = EpisodeRepositoryImpl(db)
            val episode = Episode.create().copy(
                animeId = anime.id,
                url = "old",
                episodeNumber = 7.0,
                lastSecondSeen = 300,
                totalSeconds = 900,
                bookmark = true,
                dateFetch = 123,
            )
            val id = repo.reconcile(listOf(episode), emptyList(), emptyList()).single().id
            db.historyQueries.upsert(id, Date(1000))
            repo.reconcile(emptyList(), listOf(EpisodeUpdate(id, url = "new")), emptyList())
            val failed = runCatching {
                repo.reconcile(
                    listOf(episode.copy(url = "extra"), episode.copy(animeId = -100)),
                    emptyList(),
                    listOf(id),
                )
            }
            assertTrue(failed.isFailure)
            driver.close()
            driver = AppBindings.providesSqlDriver(context)
            val reopened = AppBindings.providesDatabase(driver)
            val saved = EpisodeRepositoryImpl(reopened).getEpisodeByAnimeId(anime.id).single()
            assertEquals(id, saved.id)
            assertEquals("new", saved.url)
            assertEquals(300L, saved.lastSecondSeen)
            assertEquals(900L, saved.totalSeconds)
            assertEquals(123L, saved.dateFetch)
            assertTrue(saved.bookmark)
            val history = reopened.historyQueries.getHistoryByEpisodeUrlAndAnimeId("new", anime.id).awaitAsOne()
            assertEquals(id, history.episode_id)
            assertEquals(Date(1000), history.last_seen)
        } finally {
            driver.close()
            context.deleteDatabase("tachiyomi.animedb")
        }
    }
}
