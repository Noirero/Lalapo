package eu.kanade.domain.track.store

import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.track.model.Track

class DelayedTrackingStoreTest {
    @Test
    fun `legacy collisions and reassigned links cannot receive progress`() {
        fun link(row: Long, anime: Long, service: Long, remote: Long) = mockk<Track> {
            every { id } returns row
            every { animeId } returns anime
            every { trackerId } returns service
            every { remoteId } returns remote
        }
        assertNull(DelayedTrackingStore.parse("17", 3f))
        val original = link(42, 17, 1, 7)
        val item = checkNotNull(DelayedTrackingStore.parse(DelayedTrackingStore.keyFor(original), 3f))
        assertTrue(item.matches(original))
        assertFalse(item.matches(link(17, 42, 1, 7)))
        assertFalse(item.matches(link(42, 18, 1, 7)))
        assertFalse(item.matches(link(42, 17, 2, 7)))
        assertFalse(item.matches(link(42, 17, 1, 8)))
    }
}
