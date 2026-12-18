// AM (SYNC) -->
package eu.kanade.tachiyomi.data.connection.syncmiru

import android.content.Context
import app.cash.sqldelight.async.coroutines.awaitAsList
import dev.zacsweers.metro.Inject
import eu.kanade.domain.connection.SyncPreferences
import eu.kanade.tachiyomi.data.backup.BackupNotifier
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupEpisode
import eu.kanade.tachiyomi.data.backup.restore.BackupRestorer
import eu.kanade.tachiyomi.data.backup.restore.RestoreOptions
import eu.kanade.tachiyomi.data.backup.restore.restorers.AnimeRestorer
import eu.kanade.tachiyomi.data.connection.syncmiru.service.GoogleDriveSyncService
import eu.kanade.tachiyomi.data.connection.syncmiru.service.SyncData
import eu.kanade.tachiyomi.data.connection.syncmiru.service.SyncService
import eu.kanade.tachiyomi.data.connection.syncmiru.service.SyncYomiSyncService
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.preference.Preference
import tachiyomi.data.Database
import tachiyomi.data.Episodes
import tachiyomi.data.anime.AnimeMapper.mapAnime
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.category.interactor.GetCategories
import kotlin.system.measureTimeMillis
import logcat.logcat as log

internal suspend fun syncProviders(
    services: List<SyncService>,
    local: SyncData,
    apply: suspend (Backup) -> Unit,
    complete: () -> Unit,
) {
    check(services.isNotEmpty()) { "No sync provider configured" }
    // Do not let preferences restored from one provider redirect the next upload.
    val results = services.map { service ->
        currentCoroutineContext().ensureActive()
        checkNotNull(service.doSync(local)) { "Sync provider failed" }
    }
    for (result in results) {
        currentCoroutineContext().ensureActive()
        if (result !== local.backup) {
            val options = local.options
            // Preserve excluded remote data in the upload, but keep it out of this restore.
            apply(
                result.copy(
                    backupAnime = if (options.animeHistory) {
                        result.backupAnime
                    } else {
                        result.backupAnime.map { it.copy(history = emptyList()) }
                    },
                    backupPreferences = result.backupPreferences.takeIf { options.appSettings }.orEmpty()
                        .filterNot {
                            it.key in SyncPreferences.selectorKeys ||
                                (!options.privateSettings && Preference.isPrivate(it.key))
                        },
                    backupSourcePreferences = result.backupSourcePreferences.takeIf { options.sourceSettings }.orEmpty()
                        .mapNotNull { source ->
                            val allowed = source.prefs.filterNot {
                                !options.privateSettings &&
                                    Preference.isPrivate(it.key)
                            }
                            allowed.takeIf { it.isNotEmpty() }?.let { source.copy(prefs = it) }
                        },
                ),
            )
        }
    }
    currentCoroutineContext().ensureActive()
    complete()
}

/**
 * A manager to handle synchronization tasks in the app, such as updating
 * sync preferences and performing synchronization with a remote server.
 *
 * @property context The application context.
 */
@Inject
class SyncManager(
    private val context: Context,
    private val database: Database,
    private val syncPreferences: SyncPreferences,
    private val getCategories: GetCategories,
    private val backupCreatorFactory: BackupCreator.Factory,
    private val backupRestorerFactory: BackupRestorer.Factory,
    private val backupNotifier: BackupNotifier,
    private val notifier: SyncNotifier,
    private val animeRestorer: AnimeRestorer,
) {
    private val json: Json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /**
     * Syncs data with a sync service.
     *
     * This function retrieves local data (favorites, anime, extensions, and categories)
     * from the database using the BackupManager, then synchronizes the data with a sync service.
     */
    suspend fun syncData() {
        // Reset isSyncing in case it was left over or failed syncing during restore.

        database.transaction {
            database.animesQueries.resetIsSyncing()
            database.episodesQueries.resetIsSyncing()
        }

        val syncOptions = syncPreferences.getSyncSettings()
        val backupOptions = BackupOptions(
            libraryEntries = syncOptions.animelibEntries,
            categories = syncOptions.animeCategories,
            episodes = syncOptions.episodes,
            tracking = syncOptions.animeTracking,
            history = syncOptions.animeHistory,
            appSettings = syncOptions.appSettings,
            sourceSettings = syncOptions.sourceSettings,
            privateSettings = syncOptions.privateSettings,
            // AM (CUSTOM_INFORMATION) -->
            customInfo = syncOptions.customInfo,
            // <-- AM (CUSTOM_INFORMATION)
        )

        log(LogPriority.DEBUG) { "Begin create backup" }
        val backupCreator = backupCreatorFactory.create(isAutoBackup = false)
        val (backupAnime, backupCategories) = database.transactionWithResult {
            val categories = backupCreator.backupCategories(backupOptions)
            val categoryCounts = categories.groupingBy { it.order }.eachCount()
            val anime = backupCreator.backupAnimes(getAllAnimeThatNeedsSync(), backupOptions).map { entry ->
                check(entry.categories.all { categoryCounts[it] == 1 }) {
                    "Local sync snapshot has missing or ambiguous category membership"
                }
                entry.copy(categoryMembershipComplete = syncOptions.animeCategories)
            }
            anime to categories
        }
        val backup = Backup(
            backupAnime = backupAnime,
            backupCategories = backupCategories,
            backupSources = backupCreator.backupSources(backupAnime),
            backupPreferences = backupCreator.backupAppPreferences(backupOptions)
                .filterNot { it.key in SyncPreferences.selectorKeys },
            backupSourcePreferences = backupCreator.backupSourcePreferences(backupOptions),
        )
        log(LogPriority.DEBUG) { "End create backup" }

        // Create the SyncData object
        val syncData = SyncData(
            deviceId = syncPreferences.uniqueDeviceID(),
            backup = backup,
            options = syncOptions,
        )

        val services = buildList<SyncService> {
            if (syncPreferences.googleDriveRefreshToken.get().isNotBlank()) {
                add(GoogleDriveSyncService(context, json, syncPreferences))
            }
            if (syncPreferences.clientAPIKey.get().isNotBlank()) {
                add(SyncYomiSyncService(context, json, syncPreferences, notifier))
            }
        }
        syncProviders(
            services,
            syncData,
            apply = { remote ->
                val (favorites, removed) = animeFilterFavorites(remote, syncOptions.animeCategories)
                if (syncOptions.animelibEntries) animeUpdateNonFavorites(removed)
                val options = RestoreOptions(
                    libraryEntries = syncOptions.animelibEntries && favorites.isNotEmpty(),
                    categories = syncOptions.animeCategories &&
                        (remote.backupCategories.isNotEmpty() || favorites.any { it.categoryMembershipComplete }),
                    appSettings = syncOptions.appSettings && remote.backupPreferences.isNotEmpty(),
                    sourceSettings = syncOptions.sourceSettings && remote.backupSourcePreferences.isNotEmpty(),
                    extensionStores = false,
                    customButtons = false,
                )
                if (options.canRestore()) {
                    backupRestorerFactory.create(backupNotifier, isSync = true)
                        .restore(remote.copy(backupAnime = favorites), options)
                }
            },
            complete = {
                syncPreferences.lastSyncTimestamp.set(System.currentTimeMillis())
                notifier.showSyncSuccess("Sync completed successfully")
            },
        )
    }

    /**
     * Retrieves all anime from the local database.
     *
     * @return a list of all anime stored in the database
     */
    private suspend fun getAllAnimeFromDB(): List<Anime> {
        return database.animesQueries.getAllAnime(::mapAnime).awaitAsList()
    }

    private suspend fun getAllAnimeThatNeedsSync(): List<Anime> {
        return database.animesQueries.getAnimesWithFavoriteTimestamp(::mapAnime).awaitAsList()
    }

    private suspend fun isAnimeDifferent(
        localAnime: Anime,
        remoteAnime: BackupAnime,
        categoryNames: Map<Long, String>?,
    ): Boolean {
        val localEpisodes = database.episodesQueries.getEpisodesByAnimeId(localAnime.id, 0).awaitAsList()

        if (areEpisodesDifferent(localEpisodes, remoteAnime.episodes)) {
            return true
        }

        if (localAnime.favorite != remoteAnime.favorite || localAnime.version != remoteAnime.version) {
            return true
        }

        if (categoryNames != null && (remoteAnime.categoryMembershipComplete || remoteAnime.categories.isNotEmpty())) {
            val localCategories = getCategories.await(localAnime.id).mapTo(hashSetOf()) { it.name }
            return localCategories != remoteAnime.categories.mapTo(hashSetOf()) { categoryNames[it] }
        }

        return false
    }

    private fun areEpisodesDifferent(localEpisodes: List<Episodes>, remoteEpisodes: List<BackupEpisode>): Boolean {
        val localEpisodeMap = localEpisodes.associateBy { it.url }
        val remoteEpisodeMap = remoteEpisodes.associateBy { it.url }

        if (localEpisodeMap.size != remoteEpisodeMap.size) {
            return true
        }

        for ((url, localEpisode) in localEpisodeMap) {
            val remoteEpisode = remoteEpisodeMap[url]

            // If a matching remote Episode doesn't exist, or the version numbers are different, consider them different
            if (remoteEpisode == null || localEpisode.version != remoteEpisode.version) {
                return true
            }
        }

        return false
    }

    private suspend fun animeFilterFavorites(
        backup: Backup,
        syncCategories: Boolean,
    ): Pair<List<BackupAnime>, List<BackupAnime>> {
        val favorites = mutableListOf<BackupAnime>()
        val nonFavorites = mutableListOf<BackupAnime>()
        val logTag = "filterFavoritesAndNonFavorites"
        val categoryNames = backup.backupCategories.associate { it.order to it.name }.takeIf { syncCategories }

        val elapsedTimeMillis = measureTimeMillis {
            val databaseAnime = getAllAnimeFromDB()
            val localAnimeMap = databaseAnime.associateBy {
                Triple(it.source, it.url, it.title)
            }

            log(LogPriority.DEBUG, logTag) { "Starting to filter favorites and non-favorites from backup data." }

            backup.backupAnime.forEach { remoteAnime ->
                val compositeKey = Triple(remoteAnime.source, remoteAnime.url, remoteAnime.title)
                val localAnime = localAnimeMap[compositeKey]
                when {
                    // Checks if the anime is in favorites and needs updating or adding
                    remoteAnime.favorite -> {
                        if (localAnime == null || isAnimeDifferent(localAnime, remoteAnime, categoryNames)) {
                            log(LogPriority.DEBUG, logTag) { "Adding to favorites: ${remoteAnime.title}" }
                            favorites.add(remoteAnime)
                        } else {
                            log(LogPriority.DEBUG, logTag) { "Already up-to-date favorite: ${remoteAnime.title}" }
                        }
                    }
                    // Handle non-favorites
                    !remoteAnime.favorite -> {
                        log(LogPriority.DEBUG, logTag) { "Adding to non-favorites: ${remoteAnime.title}" }
                        nonFavorites.add(remoteAnime)
                    }
                }
            }
        }

        val minutes = elapsedTimeMillis / 60000
        val seconds = (elapsedTimeMillis % 60000) / 1000
        log(LogPriority.DEBUG, logTag) {
            "Filtering completed in ${minutes}m ${seconds}s. Favorites found: ${favorites.size}, " +
                "Non-favorites found: ${nonFavorites.size}"
        }

        return Pair(favorites, nonFavorites)
    }

    /**
     * Updates the non-favorite anime in the local database with their favorite status from the backup.
     * @param nonFavorites the list of non-favorite BackupAnime objects from the backup.
     */
    private suspend fun animeUpdateNonFavorites(nonFavorites: List<BackupAnime>) {
        val localAnimeList = getAllAnimeFromDB()

        val localAnimeMap = localAnimeList.associateBy { Triple(it.source, it.url, it.title) }

        nonFavorites.forEach { nonFavorite ->
            val key = Triple(nonFavorite.source, nonFavorite.url, nonFavorite.title)
            localAnimeMap[key]?.let { localAnime ->
                if (localAnime.favorite != nonFavorite.favorite) {
                    val updatedAnime = localAnime.copy(favorite = nonFavorite.favorite)
                    animeRestorer.updateAnime(updatedAnime)
                }
            }
        }
    }
}
// <-- AM (SYNC)
