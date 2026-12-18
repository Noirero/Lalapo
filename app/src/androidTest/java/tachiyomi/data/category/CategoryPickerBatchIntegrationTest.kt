package tachiyomi.data.category

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import eu.kanade.domain.anime.interactor.UpdateAnime
import eu.kanade.tachiyomi.animesource.model.AnimeUpdateStrategy
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.restore.SeasonParents
import eu.kanade.tachiyomi.data.backup.restore.restorers.AnimeRestorer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import mihon.app.di.AppBindings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.data.anime.AnimeRepositoryImpl
import tachiyomi.data.anime.CustomAnimeRepositoryImpl
import tachiyomi.data.episode.EpisodeRepositoryImpl
import tachiyomi.data.track.TrackRepositoryImpl
import tachiyomi.domain.anime.interactor.FetchInterval
import tachiyomi.domain.anime.interactor.GetAnimeByUrlAndSourceId
import tachiyomi.domain.anime.interactor.SetCustomAnimeInfo
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.domain.track.interactor.InsertTrack

@RunWith(AndroidJUnit4::class)
class CategoryPickerBatchIntegrationTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var driver: app.cash.sqldelight.db.SqlDriver
    private lateinit var database: tachiyomi.data.Database
    private lateinit var sets: CategorySetRepositoryImpl
    private lateinit var animeRepository: AnimeRepositoryImpl
    private val preferencesName = "picker_batch_integration_test"

    @Before
    fun setUp() {
        context.deleteDatabase("tachiyomi.animedb")
        context.getSharedPreferences(preferencesName, 0).edit().clear().commit()
        driver = AppBindings.providesSqlDriver(context)
        database = AppBindings.providesDatabase(driver)
        sets = CategorySetRepositoryImpl(
            database,
            CategoryRepositoryImpl(database),
            LibraryPreferences(AndroidPreferenceStore(context.getSharedPreferences(preferencesName, 0))),
        )
        animeRepository = AnimeRepositoryImpl(database)
    }

    @After
    fun tearDown() {
        driver.close()
        context.deleteDatabase("tachiyomi.animedb")
        context.getSharedPreferences(preferencesName, 0).edit().clear().commit()
    }

    private suspend fun category(name: String, setId: Long): Long {
        val order = database.categoriesQueries.getCategories().awaitAsList().size.toLong()
        sets.createCategoryInSet(Category(0, name, order, 0, false), setId)
        return database.categoriesQueries.getCategories().awaitAsList().single { it.name == name }.id
    }

    private suspend fun anime(url: String, isFavorite: Boolean = true): Long {
        return database.animesQueries.insertReturningId(
            source = 1L,
            url = url,
            artist = null,
            author = null,
            description = null,
            genre = null,
            title = url,
            status = 0L,
            thumbnailUrl = null,
            favorite = isFavorite,
            lastUpdate = 0L,
            nextUpdate = 0L,
            calculateInterval = 0L,
            initialized = true,
            viewerFlags = 0L,
            episodeFlags = 0L,
            coverLastModified = 0L,
            dateAdded = 0L,
            updateStrategy = AnimeUpdateStrategy.ALWAYS_UPDATE,
            version = 0L,
            notes = "",
            fetchType = FetchType.Episodes,
            parentId = null,
            seasonFlags = 0L,
            seasonNumber = 0.0,
            seasonSourceOrder = 0L,
            backgroundUrl = null,
            backgroundLastModified = 0L,
            memo = JsonObject(emptyMap()),
        ).awaitAsOne()
    }

    private suspend fun memberships(animeId: Long): Set<Long> {
        return database.categoriesQueries.getCategoriesByAnimeId(animeId).awaitAsList().map { it.id }.toSet()
    }

    @Test
    fun bulkChangePreservesHiddenAndOtherSetMemberships() = runBlocking {
        val default = sets.getSets().single().id
        val second = sets.create("Second")
        val hidden = category("Hidden", default)
        val other = category("Other Set", second)
        val shared = category("Shared", default)
        database.categoriesQueries.updateHidden(hidden = 1L, categoryId = hidden)
        val a = anime("test://bulk-a")
        val b = anime("test://bulk-b")
        database.animes_categoriesQueries.insert(a, hidden)
        database.animes_categoriesQueries.insert(a, other)
        database.animes_categoriesQueries.insert(a, shared)
        database.animes_categoriesQueries.insert(b, hidden)

        animeRepository.applyCategoryChanges(listOf(a, b), mapOf(shared to true, other to false))

        assertEquals(setOf(hidden, shared), memberships(a))
        assertEquals(setOf(hidden, shared), memberships(b))
        assertEquals(true, database.categoriesQueries.getCategory(hidden).awaitAsList().single().hidden == 1L)
    }

    @Test
    fun invalidOrDeletedCategoryAbortsWholeBatch() = runBlocking {
        val default = sets.getSets().single().id
        val categoryId = category("Persist", default)
        val a = anime("test://rollback-a")
        val b = anime("test://rollback-b")
        database.animes_categoriesQueries.insert(a, categoryId)
        assertTrue(
            runCatching {
                animeRepository.applyCategoryChanges(
                    listOf(a, b),
                    mapOf(categoryId to false, -55L to true),
                )
            }.isFailure,
        )
        assertEquals(setOf(categoryId), memberships(a))
        assertEquals(emptySet<Long>(), memberships(b))
        assertTrue(
            runCatching {
                animeRepository.applyCategoryChanges(listOf(a, b), mapOf(999999L to true))
            }.isFailure,
        )
        assertEquals(setOf(categoryId), memberships(a))
    }

    @Test
    fun addToLibraryAndMembershipAreCommittedTogether() = runBlocking {
        val setId = sets.create("Later")
        val target = category("Later category", setId)
        val a = anime("test://new-library", isFavorite = false)
        assertFalse(animeRepository.getAnimeById(a).favorite)

        animeRepository.applyCategoryChanges(listOf(a), mapOf(target to true), addToLibrary = true)

        assertEquals(setOf(target), memberships(a))
        assertTrue(animeRepository.getAnimeById(a).favorite)
    }

    @Test
    fun noPendingChangesDoesNotModifyMemberships() = runBlocking {
        val categoryId = category("Untouched", sets.getSets().single().id)
        val a = anime("test://cancel")
        database.animes_categoriesQueries.insert(a, categoryId)
        animeRepository.applyCategoryChanges(listOf(a), emptyMap())

        assertEquals(setOf(categoryId), memberships(a))
    }

    @Test
    fun removingLastMembershipAdvancesSyncVersionOnlyOnce() = runBlocking {
        val categoryId = category("Remove", sets.getSets().single().id)
        val animeId = anime("test://remove")
        database.animes_categoriesQueries.insert(animeId, categoryId)
        val version = animeRepository.getAnimeById(animeId).version

        repeat(2) {
            animeRepository.applyCategoryChanges(listOf(animeId), mapOf(categoryId to false))
            assertTrue(memberships(animeId).isEmpty())
            assertEquals(version + 1, animeRepository.getAnimeById(animeId).version)
        }
    }

    @Test
    fun onlyAnExplicitSyncSnapshotMayClearTheLastMembership() = runBlocking {
        val categoryId = category("Keep unless explicitly cleared", sets.getSets().single().id)
        val url = "test://clear"
        val animeId = anime(url)
        database.animes_categoriesQueries.insert(animeId, categoryId)
        val episodes = EpisodeRepositoryImpl(database)
        val tracks = TrackRepositoryImpl(database)
        val fetchInterval = FetchInterval(GetEpisodesByAnimeId(episodes))
        val restorer = AnimeRestorer(
            database,
            GetCategories(CategoryRepositoryImpl(database)),
            GetAnimeByUrlAndSourceId(animeRepository),
            episodes,
            UpdateAnime(animeRepository, fetchInterval),
            GetTracks(tracks),
            InsertTrack(tracks),
            SetCustomAnimeInfo(CustomAnimeRepositoryImpl(context)),
            fetchInterval,
        )

        val version = animeRepository.getAnimeById(animeId).version
        val legacy = BackupAnime(1, url, title = url, version = version)
        val cleared = legacy.copy(categoryMembershipComplete = true)
        restorer.restore(legacy, emptyList(), null, SeasonParents(listOf(legacy)), applyEmptyCategories = true)
        assertEquals(setOf(categoryId), memberships(animeId))
        restorer.restore(cleared, emptyList(), null, SeasonParents(listOf(cleared)), applyEmptyCategories = false)
        assertEquals(setOf(categoryId), memberships(animeId))
        val stale = cleared.copy(version = version - 1)
        restorer.restore(stale, emptyList(), null, SeasonParents(listOf(stale)), applyEmptyCategories = true)
        assertEquals(setOf(categoryId), memberships(animeId))
        repeat(2) {
            restorer.restore(cleared, emptyList(), null, SeasonParents(listOf(cleared)), applyEmptyCategories = true)
            assertTrue(memberships(animeId).isEmpty())
        }
    }

    @Test
    fun movedCategoryRetainsIdentityAndPendingSelection() = runBlocking {
        val source = sets.getSets().single().id
        val target = sets.create("Target")
        val categoryId = category("Moving", source)
        val animeId = anime("test://move")
        sets.moveCategories(listOf(categoryId), target)

        animeRepository.applyCategoryChanges(listOf(animeId), mapOf(categoryId to true))

        assertEquals(setOf(categoryId), memberships(animeId))
        assertEquals(target, database.category_setsQueries.getCategorySet(categoryId).awaitAsOne())
    }
}
