package eu.kanade.tachiyomi.data.backup.restore.restorers

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import eu.kanade.domain.anime.interactor.UpdateAnime
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupTracking
import eu.kanade.tachiyomi.data.backup.restore.SeasonParents
import kotlinx.coroutines.runBlocking
import mihon.app.di.AppBindings
import org.junit.Assert.assertEquals
import org.junit.Test
import tachiyomi.data.anime.AnimeRepositoryImpl
import tachiyomi.data.anime.CustomAnimeRepositoryImpl
import tachiyomi.data.category.CategoryRepositoryImpl
import tachiyomi.data.episode.EpisodeRepositoryImpl
import tachiyomi.data.track.TrackRepositoryImpl
import tachiyomi.domain.anime.interactor.FetchInterval
import tachiyomi.domain.anime.interactor.GetAnimeByUrlAndSourceId
import tachiyomi.domain.anime.interactor.SetCustomAnimeInfo
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.episode.interactor.GetEpisodesByAnimeId
import java.io.File
import java.nio.file.Files

class TrackerRestoreIntegrationTest {
    @Test
    fun conflictingBackupKeepsLocalLinkAndOnlyMatchingIdentityCanAdvanceProgress() = runBlocking {
        val application = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = Files.createTempDirectory(application.cacheDir.toPath(), "tracker-restore").toFile()
        val context = object : ContextWrapper(application) {
            override fun getApplicationContext(): Context = this
            override fun getDatabasePath(name: String) = File(directory, name)
        }
        try {
            AppBindings.providesSqlDriver(context).use { driver ->
                val db = AppBindings.providesDatabase(driver)
                val animeRepository = AnimeRepositoryImpl(db)
                val episodes = EpisodeRepositoryImpl(db)
                val tracks = TrackRepositoryImpl(db)
                val interval = FetchInterval(GetEpisodesByAnimeId(episodes))
                val restorer = AnimeRestorer(
                    db,
                    GetCategories(CategoryRepositoryImpl(db)),
                    GetAnimeByUrlAndSourceId(animeRepository),
                    episodes,
                    UpdateAnime(animeRepository, interval),
                    tracks,
                    SetCustomAnimeInfo(CustomAnimeRepositoryImpl(context)),
                    interval,
                )
                val anime = animeRepository.insertNetworkAnime(
                    listOf(Anime.create().copy(url = "/anime", source = 1, ogTitle = "Anime")),
                ).single()
                val localLink = BackupTracking(2, 820, mediaId = 210, title = "Local", lastEpisodeSeen = 3f)
                tracks.insert(localLink.getTrackImpl().copy(animeId = anime.id))
                val saved = tracks.getTracksByAnimeId(anime.id).single()

                suspend fun restore(vararg links: BackupTracking): List<Long> {
                    val entry = BackupAnime(1, anime.url, title = anime.ogTitle, tracking = links.toList())
                    return restorer.restore(
                        entry,
                        emptyList(),
                        null,
                        SeasonParents(listOf(entry)),
                        applyEmptyCategories = false,
                    )
                }

                val olderLink = localLink.copy(mediaId = 110, libraryId = 710, lastEpisodeSeen = 8f)
                assertEquals(listOf(2L), restore(olderLink))
                assertEquals(saved, tracks.getTracksByAnimeId(anime.id).single())
                assertEquals(listOf(2L), restore(localLink.copy(libraryId = 710, lastEpisodeSeen = 8f)))
                assertEquals(saved, tracks.getTracksByAnimeId(anime.id).single())
                assertEquals(listOf(2L), restore(localLink, olderLink))
                assertEquals(saved, tracks.getTracksByAnimeId(anime.id).single())
                assertEquals(emptyList<Long>(), restore(localLink.copy(lastEpisodeSeen = 8f)))
                assertEquals(saved.copy(lastEpisodeSeen = 8.0), tracks.getTracksByAnimeId(anime.id).single())
                assertEquals(emptyList<Long>(), restore(localLink.copy(syncId = 1, libraryId = 0)))
                assertEquals(setOf(1L, 2L), tracks.getTracksByAnimeId(anime.id).map { it.trackerId }.toSet())
            }
        } finally {
            directory.deleteRecursively()
        }
    }
}
