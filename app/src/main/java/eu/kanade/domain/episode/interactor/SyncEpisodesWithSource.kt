package eu.kanade.domain.episode.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.domain.anime.interactor.GetExcludedScanlators
import eu.kanade.domain.anime.interactor.UpdateAnime
import eu.kanade.domain.anime.model.toSAnime
import eu.kanade.domain.episode.model.copyFromSEpisode
import eu.kanade.domain.episode.model.toSEpisode
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import tachiyomi.data.episode.EpisodeSanitizer
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.episode.interactor.ShouldUpdateDbEpisode
import tachiyomi.domain.episode.model.Episode
import tachiyomi.domain.episode.model.EpisodeUpdate
import tachiyomi.domain.episode.model.NoEpisodesException
import tachiyomi.domain.episode.repository.EpisodeRepository
import tachiyomi.domain.episode.service.EpisodeRecognition
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.source.local.isLocal
import java.lang.Long.max
import java.util.TreeSet
import kotlin.time.Clock

@Inject
class SyncEpisodesWithSource(
    private val downloadManager: DownloadManager,
    private val downloadProvider: DownloadProvider,
    private val episodeRepository: EpisodeRepository,
    private val shouldUpdateDbEpisode: ShouldUpdateDbEpisode,
    private val updateAnime: UpdateAnime,
    private val getExcludedScanlators: GetExcludedScanlators,
    private val libraryPreferences: LibraryPreferences,
) {

    /**
     * Method to synchronize db episodes with source ones
     *
     * @param rawSourceEpisodes the episodes from the source.
     * @param anime the anime the episodes belong to.
     * @param source the source the anime belongs to.
     * @return Newly added episodes
     */
    suspend fun await(
        rawSourceEpisodes: List<SEpisode>,
        anime: Anime,
        source: AnimeSource,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
    ): List<Episode> {
        if (rawSourceEpisodes.isEmpty() && !source.isLocal()) {
            throw NoEpisodesException()
        }

        val timeZone = TimeZone.currentSystemDefault()
        val now = Clock.System.now().toLocalDateTime(timeZone)
        val nowMillis = now.toInstant(timeZone).toEpochMilliseconds()

        val dbEpisodes = episodeRepository.getEpisodeByAnimeId(anime.id)
        val sourceEpisodes = rawSourceEpisodes
            .distinctBy { it.url }
            .mapIndexed { i, sEpisode ->
                val original = Episode.create()
                    .copyFromSEpisode(sEpisode)
                    .copy(name = with(EpisodeSanitizer) { sEpisode.name.sanitize(anime.title) })
                    .copy(animeId = anime.id, sourceOrder = i.toLong())
                val episode = if (source is AnimeHttpSource) {
                    val prepared = original.toSEpisode()
                    @Suppress("DEPRECATION")
                    source.prepareNewEpisode(prepared, anime.toSAnime())
                    original.copyFromSEpisode(prepared)
                } else {
                    original
                }
                episode.copy(
                    episodeNumber = EpisodeRecognition.parseEpisodeNumber(
                        anime.title,
                        episode.name,
                        episode.episodeNumber,
                    ),
                )
            }

        val newEpisodes = mutableListOf<Episode>()
        val updatedEpisodes = mutableListOf<EpisodeUpdate>()
        val renames = mutableListOf<Pair<Episode, Episode>>()
        val replacements = episodeReplacements(dbEpisodes, sourceEpisodes)
        val retainedUrls = sourceEpisodes.mapTo(hashSetOf()) { it.url }
        replacements.values.mapTo(retainedUrls) { it.url }
        val removedEpisodes = dbEpisodes.filterNot { it.url in retainedUrls }

        // Used to not set upload date of older episodes
        // to a higher value than newer episodes
        var maxSeenUploadDate = 0L

        for (episode in sourceEpisodes) {
            val dbEpisode = dbEpisodes.find { it.url == episode.url } ?: replacements[episode.url]

            if (dbEpisode == null) {
                val toAddEpisode = if (episode.dateUpload == 0L) {
                    val altDateUpload = if (maxSeenUploadDate == 0L) nowMillis else maxSeenUploadDate
                    episode.copy(dateUpload = altDateUpload)
                } else {
                    maxSeenUploadDate = max(maxSeenUploadDate, episode.dateUpload)
                    episode
                }
                newEpisodes.add(toAddEpisode)
            } else if (dbEpisode.url != episode.url || shouldUpdateDbEpisode.await(dbEpisode, episode)) {
                val shouldRenameEpisode = downloadProvider.isEpisodeDirNameChanged(dbEpisode, episode) &&
                    downloadManager.isEpisodeDownloaded(
                        dbEpisode.name,
                        dbEpisode.scanlator,
                        dbEpisode.url,
                        // AM (CUSTOM_INFORMATION) -->
                        anime.ogTitle,
                        // <-- AM (CUSTOM_INFORMATION)
                        anime.source,
                    )

                if (shouldRenameEpisode) {
                    renames.add(dbEpisode to episode)
                }

                // Only write source metadata. Playback may have advanced since the read.
                updatedEpisodes.add(
                    EpisodeUpdate(
                        id = dbEpisode.id,
                        url = episode.url,
                        name = episode.name,
                        episodeNumber = episode.episodeNumber,
                        scanlator = episode.scanlator,
                        summary = episode.summary,
                        sourceOrder = episode.sourceOrder,
                        memo = episode.memo,
                        dateUpload = episode.dateUpload.takeIf { it != 0L },
                        fillermark = true.takeIf { episode.fillermark && !dbEpisode.fillermark },
                        previewUrl = episode.previewUrl.takeIf { dbEpisode.previewUrl.isNullOrBlank() },
                    ),
                )
            }
        }

        // Return if there's nothing to add, delete, or update to avoid unnecessary db transactions.
        if (newEpisodes.isEmpty() && removedEpisodes.isEmpty() && updatedEpisodes.isEmpty()) {
            if (manualFetch || anime.fetchInterval == 0 || anime.nextUpdate < fetchWindow.first) {
                updateAnime.awaitUpdateFetchInterval(
                    anime,
                    timeZone,
                    now,
                    fetchWindow,
                )
            }
            return emptyList()
        }

        val changedOrDuplicateSeenUrls = mutableSetOf<String>()

        val deletedEpisodeNumbers = TreeSet<Double>()
        val deletedSeenEpisodeNumbers = TreeSet<Double>()
        val deletedBookmarkedEpisodeNumbers = TreeSet<Double>()

        val seenEpisodeNumbers = dbEpisodes
            .asSequence()
            .filter { it.seen && it.isRecognizedNumber }
            .map { it.episodeNumber }
            .toSet()

        removedEpisodes.forEach { episode ->
            if (episode.seen) deletedSeenEpisodeNumbers.add(episode.episodeNumber)
            if (episode.bookmark) deletedBookmarkedEpisodeNumbers.add(episode.episodeNumber)
            deletedEpisodeNumbers.add(episode.episodeNumber)
        }

        val deletedEpisodeNumberDateFetchMap = removedEpisodes.sortedByDescending { it.dateFetch }
            .associate { it.episodeNumber to it.dateFetch }

        val markDuplicateAsSeen = libraryPreferences.markDuplicateSeenEpisodeAsSeen.get()
            .contains(LibraryPreferences.MARK_DUPLICATE_EPISODE_SEEN_NEW)

        // Date fetch is set in such a way that the upper ones will have bigger value than the lower ones
        // Sources MUST return the episodes from most to less recent, which is common.
        var itemCount = newEpisodes.size
        val updatedToAdd = newEpisodes.map { toAddItem ->
            var episode = toAddItem.copy(dateFetch = nowMillis + itemCount--)

            if (episode.episodeNumber in seenEpisodeNumbers && markDuplicateAsSeen) {
                changedOrDuplicateSeenUrls.add(episode.url)
                episode = episode.copy(seen = true)
            }

            if (!episode.isRecognizedNumber || episode.episodeNumber !in deletedEpisodeNumbers) return@map episode

            episode = episode.copy(
                seen = episode.episodeNumber in deletedSeenEpisodeNumbers,
                bookmark = episode.episodeNumber in deletedBookmarkedEpisodeNumbers,
            )

            // Try to to use the fetch date of the original entry to not pollute 'Updates' tab
            deletedEpisodeNumberDateFetchMap[episode.episodeNumber]?.let {
                episode = episode.copy(dateFetch = it)
            }

            changedOrDuplicateSeenUrls.add(episode.url)

            episode
        }

        val inserted = episodeRepository.reconcile(updatedToAdd, updatedEpisodes, removedEpisodes.map { it.id })
        renames.forEach { (old, new) -> downloadManager.renameEpisode(source, anime, old, new) }
        updateAnime.awaitUpdateFetchInterval(anime, timeZone, now, fetchWindow)

        // Set this anime as updated since episodes were changed
        // Note that last_update actually represents last time the episode list changed at all
        updateAnime.awaitUpdateLastUpdate(anime.id)

        val excludedScanlators = getExcludedScanlators.await(anime.id).toHashSet()

        return inserted.filterNot { it.url in changedOrDuplicateSeenUrls || it.scanlator in excludedScanlators }
    }
}

internal fun episodeReplacements(previous: List<Episode>, incoming: List<Episode>): Map<String, Episode> {
    val oldUrls = previous.groupingBy { it.url }.eachCount()
    val incomingUrls = incoming.groupingBy { it.url }.eachCount()
    val previousByNumber = previous.groupBy { it.episodeNumber }
    val incomingByNumber = incoming.groupBy { it.episodeNumber }
    return buildMap {
        for (episode in incoming) {
            val number = episode.episodeNumber
            if (episode.url in oldUrls || incomingUrls[episode.url] != 1 || !number.isFinite() || number <= 0) continue
            val old = previousByNumber[number]?.singleOrNull() ?: continue
            if (oldUrls[old.url] != 1) continue
            if (old.url !in incomingUrls && incomingByNumber[number]?.size == 1 && old.scanlator == episode.scanlator) {
                put(episode.url, old)
            }
        }
    }
}
