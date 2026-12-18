package eu.kanade.domain.track.interactor

import android.content.Context
import dev.zacsweers.metro.Inject
import eu.kanade.domain.track.model.toDbTrack
import eu.kanade.domain.track.model.toDomainTrack
import eu.kanade.domain.track.service.DelayedTrackingUpdateJob
import eu.kanade.domain.track.store.DelayedTrackingStore
import eu.kanade.domain.track.store.DelayedTrackingStore.DelayedTrackingItem
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.util.system.isOnline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withNonCancellableContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.domain.track.interactor.InsertTrack

@Inject
class TrackEpisode(
    private val getTracks: GetTracks,
    private val trackerManager: TrackerManager,
    private val insertTrack: InsertTrack,
    private val delayedTrackingStore: DelayedTrackingStore,
) {

    enum class Delivery { Sent, Queued, Skipped }

    suspend fun await(
        context: Context,
        animeId: Long,
        episodeNumber: Double,
        retry: DelayedTrackingItem? = null,
    ): List<Pair<Long, Delivery>> = withNonCancellableContext {
        val results = getTracks.await(animeId)
            .filter { retry == null || retry.matches(it) }
            .map { track ->
                async {
                    val service = trackerManager.get(track.trackerId)
                    val result = if (service == null || !service.isLoggedIn || episodeNumber <= track.lastEpisodeSeen) {
                        Delivery.Skipped
                    } else if (!context.isOnline()) {
                        delayedTrackingStore.add(track, episodeNumber)
                        Delivery.Queued
                    } else {
                        try {
                            val refreshed = service.refresh(track.toDbTrack()).toDomainTrack(idRequired = true)!!
                            val progress = maxOf(episodeNumber, refreshed.lastEpisodeSeen)
                            val updatedTrack = refreshed.copy(lastEpisodeSeen = progress)
                            if (progress > refreshed.lastEpisodeSeen) {
                                service.update(updatedTrack.toDbTrack(), true)
                            }
                            insertTrack.await(updatedTrack)
                            delayedTrackingStore.remove(
                                DelayedTrackingItem(DelayedTrackingStore.keyFor(track), track.id, progress),
                            )
                            if (progress > refreshed.lastEpisodeSeen) Delivery.Sent else Delivery.Skipped
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            delayedTrackingStore.add(track, episodeNumber)
                            logcat(LogPriority.WARN, e)
                            Delivery.Queued
                        }
                    }
                    track.trackerId to result
                }
            }
            .awaitAll()
        if (retry == null && results.any { it.second == Delivery.Queued }) {
            DelayedTrackingUpdateJob.setupTask(context)
        }
        results
    }
}
