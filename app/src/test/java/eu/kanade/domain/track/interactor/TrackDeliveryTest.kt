package eu.kanade.domain.track.interactor

import android.content.Context
import eu.kanade.domain.track.model.toDbTrack
import eu.kanade.domain.track.service.DelayedTrackingUpdateJob
import eu.kanade.domain.track.store.DelayedTrackingStore
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.util.system.isOnline
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.domain.track.model.Track
import java.io.IOException

class TrackDeliveryTest {
    @Test
    fun `reports each service after sending or queuing and skips newer remote progress`() = runTest {
        val context = mockk<Context>()
        val first = Track(1, 7, 1, 20, 21, "Anime", 1.0, 12, 1, 0.0, "", 0, 0, false)
        val second = first.copy(id = 2, trackerId = 2)
        val third = first.copy(id = 3, trackerId = 3)
        val tracks = mockk<GetTracks>()
        coEvery { tracks.await(7) } returns listOf(first, second, third)
        val trackers = mockk<TrackerManager>()
        val queue = mockk<DelayedTrackingStore>(relaxed = true)
        val action = TrackEpisode(tracks, trackers, mockk(relaxed = true), queue)
        for (item in listOf(first, second, third)) {
            val service = mockk<BaseTracker>()
            every { trackers.get(item.trackerId) } returns service
            every { service.isLoggedIn } returns true
            coEvery { service.refresh(any()) } returns item.copy(
                lastEpisodeSeen = if (item == third) 8.0 else 1.0,
            ).toDbTrack()
            coEvery { service.update(any(), true) } answers {
                if (item == second) throw IOException("unavailable")
                firstArg()
            }
        }
        mockkStatic(Context::isOnline)
        mockkObject(DelayedTrackingUpdateJob.Companion)
        try {
            every { context.isOnline() } returns true
            every { DelayedTrackingUpdateJob.setupTask(context) } returns Unit
            assertEquals(
                listOf(
                    1L to TrackEpisode.Delivery.Sent,
                    2L to TrackEpisode.Delivery.Queued,
                    3L to TrackEpisode.Delivery.Skipped,
                ),
                action.await(context, 7, 5.0),
            )
            verify(exactly = 1) { queue.add(second, 5.0) }
            verify(exactly = 1) { DelayedTrackingUpdateJob.setupTask(context) }
        } finally {
            unmockkObject(DelayedTrackingUpdateJob.Companion)
            unmockkStatic(Context::isOnline)
        }
    }
}
