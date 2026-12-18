package eu.kanade.tachiyomi.data.backup.restore.restorers

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import dev.zacsweers.metro.Inject
import eu.kanade.domain.anime.interactor.UpdateAnime
import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupEpisode
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupTracking
import eu.kanade.tachiyomi.data.backup.restore.SeasonParents
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import tachiyomi.data.Database
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.UpdateStrategyColumnAdapter
import tachiyomi.domain.anime.interactor.FetchInterval
import tachiyomi.domain.anime.interactor.GetAnimeByUrlAndSourceId
import tachiyomi.domain.anime.interactor.SetCustomAnimeInfo
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.anime.model.CustomAnimeInfo
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.episode.model.Episode
import tachiyomi.domain.episode.repository.EpisodeRepository
import tachiyomi.domain.track.model.Track
import tachiyomi.domain.track.repository.TrackRepository
import java.util.Date
import kotlin.math.max
import kotlin.time.Clock

@Inject
class AnimeRestorer(
    private val database: Database,
    private val getCategories: GetCategories,
    private val getAnimeByUrlAndSourceId: GetAnimeByUrlAndSourceId,
    private val episodeRepository: EpisodeRepository,
    private val updateAnime: UpdateAnime,
    private val trackRepository: TrackRepository,
    // AM (CUSTOM_INFORMATION) -->
    private val setCustomAnimeInfo: SetCustomAnimeInfo,
    // <-- AM (CUSTOM_INFORMATION)
    fetchInterval: FetchInterval,
) {

    private val timeZone = TimeZone.currentSystemDefault()
    private val now = Clock.System.now().toLocalDateTime(timeZone)
    private val currentFetchWindow = fetchInterval.getWindow(now.date, timeZone)

    suspend fun sortByNew(backupAnimes: List<BackupAnime>): List<BackupAnime> {
        val urlsBySource = database.animesQueries.getAllAnimeSourceAndUrl()
            .awaitAsList()
            .groupBy({ it.source }, { it.url })

        return backupAnimes
            .sortedWith(
                compareBy<BackupAnime> { it.url in urlsBySource[it.source].orEmpty() }
                    .then(compareByDescending { it.lastModifiedAt }),
            )
    }

    internal suspend fun restore(
        backupAnime: BackupAnime,
        backupCategories: List<BackupCategory>,
        // AM (CUSTOM_INFORMATION) -->
        customInfo: CustomAnimeInfo?,
        // <-- AM (CUSTOM_INFORMATION)
        // AY -->
        parents: SeasonParents,
        // <-- AY
        applyEmptyCategories: Boolean,
    ): List<Long> {
        return database.transactionWithResult {
            val dbAnime = findExistingAnime(backupAnime)
            val parentId = parents.resolve(backupAnime) { findExistingAnime(it)?.id }
            val anime = backupAnime.getAnimeImpl().copy(parentId = parentId ?: dbAnime?.parentId)
            val restoredAnime = if (dbAnime == null) {
                restoreNewAnime(anime)
            } else {
                restoreExistingAnime(anime, dbAnime)
            }
            val applyMembership = !applyEmptyCategories || dbAnime == null || backupAnime.version >= dbAnime.version

            restoreAnimeDetails(
                anime = restoredAnime,
                episodes = backupAnime.episodes,
                categories = backupAnime.categories.takeIf { applyMembership }.orEmpty(),
                backupCategories = backupCategories,
                clearCategories = applyMembership && applyEmptyCategories && backupAnime.categoryMembershipComplete,
                history = backupAnime.history,
                tracks = backupAnime.tracking,
                excludedScanlators = backupAnime.excludedScanlators,
                // AM (CUSTOM_INFORMATION) -->
                customInfo = customInfo,
                // <-- AM (CUSTOM_INFORMATION)
            )
        }
    }

    private suspend fun findExistingAnime(backupAnime: BackupAnime): Anime? {
        return getAnimeByUrlAndSourceId.await(backupAnime.url, backupAnime.source)
    }

    private suspend fun restoreExistingAnime(anime: Anime, dbAnime: Anime): Anime {
        return if (anime.version > dbAnime.version) {
            updateAnime(
                dbAnime.copyFrom(anime).copy(id = dbAnime.id, /* AY --> */ parentId = anime.parentId /* <-- AY */),
            )
        } else {
            updateAnime(
                anime.copyFrom(dbAnime).copy(id = dbAnime.id, /* AY --> */ parentId = anime.parentId /* <-- AY */),
            )
        }
    }

    private fun Anime.copyFrom(newer: Anime): Anime {
        return this.copy(
            favorite = this.favorite || newer.favorite,
            // AM (CUSTOM_INFORMATION) -->
            ogAuthor = newer.ogAuthor,
            ogArtist = newer.ogArtist,
            ogDescription = newer.ogDescription,
            ogGenre = newer.ogGenre,
            thumbnailUrl = newer.thumbnailUrl,
            ogStatus = newer.ogStatus,
            // <-- AM (CUSTOM_INFORMATION)
            initialized = this.initialized || newer.initialized,
            version = newer.version,
            // AY -->
            fetchType = newer.fetchType,
            parentId = newer.parentId,
            // <-- AY
        )
    }

    internal suspend fun updateAnime(anime: Anime): Anime {
        database.animesQueries.update(
            source = anime.source,
            url = anime.url,
            artist = anime.artist,
            author = anime.author,
            description = anime.description,
            genre = anime.genre?.joinToString(separator = ", "),
            title = anime.title,
            status = anime.status,
            thumbnailUrl = anime.thumbnailUrl,
            favorite = anime.favorite,
            lastUpdate = anime.lastUpdate,
            nextUpdate = null,
            calculateInterval = null,
            initialized = anime.initialized,
            viewer = anime.viewerFlags,
            episodeFlags = anime.episodeFlags,
            coverLastModified = anime.coverLastModified,
            dateAdded = anime.dateAdded,
            animeId = anime.id,
            updateStrategy = anime.updateStrategy.let(UpdateStrategyColumnAdapter::encode),
            version = anime.version,
            isSyncing = 1,
            notes = anime.notes,
            // AY -->
            fetchType = anime.fetchType.let(FetchTypeColumnAdapter::encode),
            parentId = anime.parentId,
            seasonFlags = anime.seasonFlags,
            seasonNumber = anime.seasonNumber,
            seasonSourceOrder = anime.seasonSourceOrder,
            backgroundUrl = anime.backgroundUrl,
            backgroundLastModified = anime.backgroundLastModified,
            memo = anime.memo.let(MemoColumnAdapter::encode),
            // <-- AY
        )
        return anime
    }

    private suspend fun restoreNewAnime(
        anime: Anime,
    ): Anime {
        return anime.copy(
            id = insertAnime(anime),
        )
    }

    private suspend fun restoreEpisodes(anime: Anime, backupEpisodes: List<BackupEpisode>) {
        if (backupEpisodes.isEmpty()) return
        val dbEpisodesByUrl = episodeRepository.getEpisodeByAnimeId(anime.id).associateBy { it.url }

        val (existingEpisodes, newEpisodes) = backupEpisodes
            .mapNotNull {
                val episode = it.toEpisodeImpl().copy(animeId = anime.id)

                val dbEpisode = dbEpisodesByUrl[episode.url]
                    ?: // New episode
                    return@mapNotNull episode

                if (episode.forComparison() == dbEpisode.forComparison()) {
                    // Same state; skip
                    return@mapNotNull null
                }

                // Update to an existing episode
                var updatedEpisode = episode
                    .copyFrom(dbEpisode)
                    .copy(
                        id = dbEpisode.id,
                        bookmark = episode.bookmark || dbEpisode.bookmark,
                        // AY -->
                        fillermark = episode.fillermark || dbEpisode.fillermark,
                        // <-- AY
                    )
                if (dbEpisode.seen && !updatedEpisode.seen) {
                    updatedEpisode = updatedEpisode.copy(
                        seen = true,
                        lastSecondSeen = dbEpisode.lastSecondSeen,
                    )
                } else if (updatedEpisode.lastSecondSeen == 0L && dbEpisode.lastSecondSeen != 0L) {
                    updatedEpisode = updatedEpisode.copy(
                        lastSecondSeen = dbEpisode.lastSecondSeen,
                    )
                }
                updatedEpisode
            }
            .partition { it.id > 0 }

        insertNewEpisodes(newEpisodes)
        updateExistingEpisodes(existingEpisodes)
    }

    private fun Episode.forComparison() =
        this.copy(id = 0L, animeId = 0L, dateFetch = 0L, dateUpload = 0L, lastModifiedAt = 0L, version = 0L)

    private suspend fun insertNewEpisodes(episodes: List<Episode>) {
        database.transaction {
            episodes.forEach { episode ->
                database.episodesQueries.insert(
                    episode.animeId,
                    episode.url,
                    episode.name,
                    episode.scanlator,
                    episode.seen,
                    episode.bookmark,
                    // AY -->
                    episode.fillermark,
                    // <-- AY
                    episode.lastSecondSeen,
                    // AY -->
                    episode.totalSeconds,
                    // <-- AY
                    episode.episodeNumber,
                    episode.sourceOrder,
                    episode.dateFetch,
                    episode.dateUpload,
                    episode.version,
                    // AY -->
                    episode.summary,
                    episode.previewUrl,
                    // <-- AY
                    episode.memo,
                )
            }
        }
    }

    private suspend fun updateExistingEpisodes(episodes: List<Episode>) {
        database.transaction {
            episodes.forEach { episode ->
                database.episodesQueries.update(
                    animeId = null,
                    url = null,
                    name = null,
                    scanlator = null,
                    // AY -->
                    summary = null,
                    previewUrl = null,
                    // <-- AY
                    seen = episode.seen,
                    bookmark = episode.bookmark,
                    // AY -->
                    fillermark = episode.fillermark,
                    // <-- AY
                    lastSecondSeen = episode.lastSecondSeen,
                    // AY -->
                    totalSeconds = episode.totalSeconds,
                    // <-- AY
                    episodeNumber = null,
                    sourceOrder = null,
                    dateFetch = null,
                    dateUpload = null,
                    episodeId = episode.id,
                    version = episode.version,
                    isSyncing = 0,
                    memo = episode.memo.let(MemoColumnAdapter::encode),
                )
            }
        }
    }

    /**
     * Inserts anime and returns id
     *
     * @return id of [Anime], null if not found
     */
    private suspend fun insertAnime(anime: Anime): Long {
        return database.animesQueries.insertReturningId(
            source = anime.source,
            url = anime.url,
            artist = anime.artist,
            author = anime.author,
            description = anime.description,
            genre = anime.genre,
            title = anime.title,
            status = anime.status,
            thumbnailUrl = anime.thumbnailUrl,
            favorite = anime.favorite,
            lastUpdate = anime.lastUpdate,
            nextUpdate = 0L,
            calculateInterval = 0L,
            initialized = anime.initialized,
            viewerFlags = anime.viewerFlags,
            episodeFlags = anime.episodeFlags,
            coverLastModified = anime.coverLastModified,
            dateAdded = anime.dateAdded,
            updateStrategy = anime.updateStrategy,
            version = anime.version,
            notes = anime.notes,
            // AY -->
            fetchType = anime.fetchType,
            parentId = anime.parentId,
            seasonFlags = anime.seasonFlags,
            seasonNumber = anime.seasonNumber,
            seasonSourceOrder = anime.seasonSourceOrder,
            backgroundUrl = anime.backgroundUrl,
            backgroundLastModified = anime.backgroundLastModified,
            // <-- AY
            memo = anime.memo,
        )
            .awaitAsOne()
    }

    private suspend fun restoreAnimeDetails(
        anime: Anime,
        episodes: List<BackupEpisode>,
        categories: List<Long>,
        backupCategories: List<BackupCategory>,
        clearCategories: Boolean,
        history: List<BackupHistory>,
        tracks: List<BackupTracking>,
        excludedScanlators: List<String>,
        // AM (CUSTOM_INFORMATION) -->
        customInfo: CustomAnimeInfo?,
        // <-- AM (CUSTOM_INFORMATION)
    ): List<Long> {
        restoreCategories(anime, categories, backupCategories, clearCategories)
        restoreEpisodes(anime, episodes)
        val trackerConflicts = restoreTracking(anime, tracks)
        restoreHistory(anime, history)
        restoreExcludedScanlators(anime, excludedScanlators)
        // AM (CUSTOM_INFORMATION) -->
        restoreEditedInfo(customInfo?.copy(id = anime.id))
        // <-- AM (CUSTOM_INFORMATION)
        updateAnime.awaitUpdateFetchInterval(anime, timeZone, now, currentFetchWindow)
        return trackerConflicts
    }

    /**
     * Restores the categories an anime is in.
     *
     * @param anime the anime whose categories have to be restored.
     * @param categories the categories to restore.
     */
    private suspend fun restoreCategories(
        anime: Anime,
        categories: List<Long>,
        backupCategories: List<BackupCategory>,
        clearCategories: Boolean,
    ) {
        if (categories.isEmpty() && !clearCategories) return
        val dbCategories = getCategories.await()
        val dbCategoriesByName = dbCategories.groupBy { it.name }
        val backupCategoriesByOrder = backupCategories.groupBy { it.order }

        val desired = categories.map { order ->
            val name = backupCategoriesByOrder[order]?.singleOrNull()?.name
            val id = name?.let { dbCategoriesByName[it]?.singleOrNull()?.id }
            if (id == null) {
                if (clearCategories) error("Cannot resolve a category in the sync snapshot")
                return // An incomplete legacy mapping must not erase memberships.
            }
            id
        }.toSet()
        val current = getCategories.await(anime.id).mapTo(hashSetOf()) { it.id }
        for (id in current - desired) {
            database.animes_categoriesQueries.deleteOneMembership(anime.id, id)
        }
        for (id in desired - current) {
            database.animes_categoriesQueries.insert(anime.id, id)
        }
    }

    private suspend fun restoreHistory(anime: Anime, backupHistory: List<BackupHistory>) {
        val toUpdate = backupHistory.mapNotNull { history ->
            val dbHistory = database.historyQueries
                .getHistoryByEpisodeUrlAndAnimeId(history.url, anime.id)
                .awaitAsOneOrNull()
            val item = history.getHistoryImpl()

            if (dbHistory == null) {
                val episode = database.episodesQueries
                    .getEpisodeByUrlAndAnimeId(history.url, anime.id)
                    .awaitAsOneOrNull()
                return@mapNotNull if (episode == null) {
                    // Episode doesn't exist; skip
                    null
                } else {
                    // New history entry
                    item.copy(episodeId = episode._id)
                }
            }

            // Update history entry
            item.copy(
                id = dbHistory._id,
                episodeId = dbHistory.episode_id,
                seenAt = max(item.seenAt?.time ?: 0L, dbHistory.last_seen?.time ?: 0L)
                    .takeIf { it > 0L }
                    ?.let { Date(it) },
            )
        }

        if (toUpdate.isEmpty()) return
        database.transaction {
            toUpdate.forEach {
                database.historyQueries.upsert(
                    it.episodeId,
                    it.seenAt,
                )
            }
        }
    }

    private suspend fun restoreTracking(anime: Anime, backupTracks: List<BackupTracking>): List<Long> {
        if (backupTracks.isEmpty()) return emptyList()
        val dbTrackByTrackerId = trackRepository.getTracksByAnimeId(anime.id).associateBy { it.trackerId }
        val conflicts = mutableListOf<Long>()

        val (existingTracks, newTracks) = backupTracks.groupBy { it.syncId }
            .mapNotNull { (trackerId, rows) ->
                val track = rows.distinct().singleOrNull()?.getTrackImpl()
                if (track == null) {
                    conflicts.add(trackerId.toLong())
                    return@mapNotNull null
                }
                val dbTrack = dbTrackByTrackerId[track.trackerId]
                    ?: // New track
                    return@mapNotNull track.copy(
                        id = 0, // Let DB assign new ID
                        animeId = anime.id,
                    )

                if (!dbTrack.matchesBackupLink(track)) {
                    conflicts.add(track.trackerId)
                    return@mapNotNull null
                }
                if (!track.lastEpisodeSeen.isFinite() || track.lastEpisodeSeen <= dbTrack.lastEpisodeSeen) {
                    return@mapNotNull null
                }

                // Update to an existing track
                dbTrack.copy(lastEpisodeSeen = track.lastEpisodeSeen)
            }
            .partition { it.id > 0 }

        if (newTracks.isNotEmpty()) trackRepository.insertAll(newTracks)
        if (existingTracks.isEmpty()) return conflicts
        database.transaction {
            existingTracks.forEach { track ->
                database.anime_syncQueries.update(
                    track.animeId,
                    track.trackerId,
                    track.remoteId,
                    track.libraryId,
                    track.title,
                    track.lastEpisodeSeen,
                    track.totalEpisodes,
                    track.status,
                    track.score,
                    track.remoteUrl,
                    track.startDate,
                    track.finishDate,
                    track.private,
                    track.id,
                )
            }
        }
        return conflicts
    }

    /**
     * Restores the excluded scanlators for the anime.
     *
     * @param anime the anime whose excluded scanlators have to be restored.
     * @param excludedScanlators the excluded scanlators to restore.
     */
    private suspend fun restoreExcludedScanlators(anime: Anime, excludedScanlators: List<String>) {
        if (excludedScanlators.isEmpty()) return
        val existingExcludedScanlators = database.excluded_scanlatorsQueries.getExcludedScanlatorsByAnimeId(anime.id)
            .awaitAsList()
        val toInsert = excludedScanlators.filter { it !in existingExcludedScanlators }
        if (toInsert.isEmpty()) return
        toInsert.forEach {
            database.excluded_scanlatorsQueries.insert(anime.id, it)
        }
    }

    // AM (CUSTOM_INFORMATION) -->
    private fun restoreEditedInfo(animeJson: CustomAnimeInfo?) {
        animeJson ?: return
        setCustomAnimeInfo.set(animeJson)
    }
    // <-- AM (CUSTOM_INFORMATION)
}

internal fun Track.matchesBackupLink(backup: Track): Boolean =
    trackerId == backup.trackerId && remoteId > 0 && remoteId == backup.remoteId &&
        libraryId?.takeIf { it > 0 } == backup.libraryId?.takeIf { it > 0 }
