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

    suspend fun await(context: Context, animeId: Long, episodeNumber: Double, retry: DelayedTrackingItem? = null) {
        withNonCancellableContext {
            val tracks = getTracks.await(animeId)
            if (tracks.isEmpty()) return@withNonCancellableContext

            tracks.mapNotNull { track ->
                if (retry != null && !retry.matches(track)) return@mapNotNull null
                val service = trackerManager.get(track.trackerId)
                if (service == null || !service.isLoggedIn || episodeNumber <= track.lastEpisodeSeen) {
                    return@mapNotNull null
                }
                if (!context.isOnline()) {
                    delayedTrackingStore.add(track, episodeNumber)
                    if (retry == null) DelayedTrackingUpdateJob.setupTask(context)
                    return@mapNotNull null
                }

                async {
                    runCatching {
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
                        } catch (e: Exception) {
                            delayedTrackingStore.add(track, episodeNumber)
                            if (retry == null) {
                                DelayedTrackingUpdateJob.setupTask(context)
                            }
                            throw e
                        }
                    }
                }
            }
                .awaitAll()
                .mapNotNull { it.exceptionOrNull() }
                .forEach { logcat(LogPriority.WARN, it) }
        }
    }
}
