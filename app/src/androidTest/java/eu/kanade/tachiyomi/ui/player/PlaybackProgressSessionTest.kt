package eu.kanade.tachiyomi.ui.player

import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.SavedStateHandle
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.async.coroutines.awaitAsOne
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.episode.model.toDbEpisode
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import mihon.app.di.AppBindings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.data.anime.AnimeRepositoryImpl
import tachiyomi.data.episode.EpisodeRepositoryImpl
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.episode.model.EpisodeUpdate
import java.io.File
import java.nio.file.Files
import java.util.Date

class PlaybackProgressSessionTest {
    @Test
    fun privatePositionIsNotCapturedAndStoredProgressSurvivesReopen() = runBlocking {
        val application = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = Files.createTempDirectory(application.cacheDir.toPath(), "private-playback").toFile()
        val context = object : ContextWrapper(application) {
            // The SQLDelight file provider resolves the database from the application context.
            override fun getApplicationContext(): Context = this
            override fun getDatabasePath(name: String) = File(directory, name)
        }
        val preferences = context.getSharedPreferences(directory.name, Context.MODE_PRIVATE)
        fun privateSession() = BasePreferences(context, AndroidPreferenceStore(preferences)).incognitoMode

        try {
            val savedStates = mutableMapOf<Long, Map<String, Any?>>()
            val episodeIds = AppBindings.providesSqlDriver(context).use { driver ->
                val db = AppBindings.providesDatabase(driver)
                val repo = EpisodeRepositoryImpl(db)
                val animes = AnimeRepositoryImpl(db).insertNetworkAnime(
                    listOf(
                        Anime.create().copy(source = 1, url = "/tracked", ogTitle = "Tracked"),
                        Anime.create().copy(source = 1, url = "/untracked", ogTitle = "Untracked"),
                    ),
                )
                db.anime_syncQueries.insert(
                    animes.first().id, 1, 3, 4, "Tracked", 0.0, 12, 1, 0.0, "", 0, 0, false,
                )
                assertTrue(File(directory, "tachiyomi.animedb").isFile)

                animes.map { anime ->
                    val id = db.episodesQueries.insertReturningId(
                        anime.id, "/episode", "Episode 1", null, false, true, false, 12_000,
                        100_000, 1.0, 1, 0, 0, 0, null, null, JsonObject(emptyMap()),
                    ).awaitAsOne()
                    db.historyQueries.upsert(id, Date(1000))

                    val old = checkNotNull(repo.getEpisodeById(id))
                    val episode = old.toDbEpisode().also { it.total_seconds = old.totalSeconds }
                    val handle = SavedStateHandle()
                    val session = PlaybackProgressSession(handle, privateSession()::get)
                    session.resumePosition = 12L

                    privateSession().set(true)
                    assertFalse(session.start(id, restoring = false))
                    assertFalse(session.recordPosition(episode, position = 45, duration = 100))
                    assertFalse(session.allowsRecording(id)) // Pause, save-state and exit use this guard.
                    assertFalse(session.recordPosition(episode, position = 99, duration = 100))
                    assertEquals(12_000L, episode.last_second_seen)
                    assertEquals(100_000L, episode.total_seconds)
                    assertFalse(episode.seen)
                    assertNull(session.resumePosition)
                    assertEquals(old, repo.getEpisodeById(id))
                    savedStates[id] = handle.keys().associateWith { handle.get<Any?>(it) }
                    id
                }
            }

            // MainActivity can turn off the global setting on a cold start. A restored player
            // cannot write the private playhead even if that reset happened before setup.
            privateSession().set(false)
            AppBindings.providesSqlDriver(context).use { driver ->
                val db = AppBindings.providesDatabase(driver)
                val repo = EpisodeRepositoryImpl(db)
                for (id in episodeIds) {
                    val old = checkNotNull(repo.getEpisodeById(id))
                    val episode = old.toDbEpisode()
                    val restoredSession = PlaybackProgressSession(
                        SavedStateHandle(savedStates.getValue(id)),
                        privateSession()::get,
                    )
                    assertFalse(restoredSession.start(id, restoring = true))
                    assertFalse(restoredSession.recordPosition(episode, position = 99, duration = 100))
                    assertEquals(12_000L, old.lastSecondSeen)
                    assertEquals(100_000L, old.totalSeconds)
                    assertFalse(old.seen)
                    assertTrue(old.bookmark)
                    val history = db.historyQueries.getHistoryByEpisodeUrlAndAnimeId(old.url, old.animeId).awaitAsOne()
                    assertEquals(Date(1000), history.last_seen)

                    val publicSession = PlaybackProgressSession(SavedStateHandle(), privateSession()::get)
                    assertTrue(publicSession.start(id, restoring = false))
                    assertTrue(publicSession.recordPosition(episode, position = 23, duration = 100))
                    repo.update(EpisodeUpdate(id = id, lastSecondSeen = episode.last_second_seen))
                    assertEquals(23_000L, repo.getEpisodeById(id)?.lastSecondSeen)

                    privateSession().set(true)
                    assertFalse(publicSession.recordPosition(episode, position = 99, duration = 100))
                    privateSession().set(false)
                    assertFalse(publicSession.allowsRecording(id))
                    assertTrue(publicSession.start(id, restoring = false))
                    assertEquals(23_000L, repo.getEpisodeById(id)?.lastSecondSeen)
                }
            }
        } finally {
            context.deleteSharedPreferences(directory.name)
            directory.deleteRecursively()
        }
    }
}
