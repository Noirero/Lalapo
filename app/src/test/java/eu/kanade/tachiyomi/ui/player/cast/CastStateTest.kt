package eu.kanade.tachiyomi.ui.player.cast

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.cast.CastEvent
import tachiyomi.cast.CastState
import tachiyomi.cast.domain.TrackInformation

class CastStateTest {
    @Test
    fun `a failed load cannot become ready and a retry owns its result`() {
        val loading = CastState().beginLoad()
        val failed = loading.finishLoad(loading.generation, false)
        assertFalse(failed.isLoading || failed.hasLoadedVideo || failed.buffering)
        assertSame(failed, failed.finishLoad(loading.generation, true))
        val retry = failed.beginLoad()
        assertSame(retry, retry.finishLoad(loading.generation, false))
        assertTrue(retry.finishLoad(retry.generation, true).hasLoadedVideo)
    }

    @Test
    fun `switching either track retains the other and omits disabled subtitles`() {
        val state = CastState(lastLoadedAudioId = 3, lastLoadedSubId = 7)
        assertArrayEquals(longArrayOf(4, 7), state.selectedTracks(4, true))
        assertArrayEquals(longArrayOf(3, 8), state.selectedTracks(8, false))
        assertArrayEquals(longArrayOf(3), state.selectedTracks(-1, false))
    }

    @Test
    fun `old callbacks cannot complete a reused track ID or index an empty list`() {
        val track = TrackInformation("EN", "en", 7, "subtitle", "text/vtt", loading = true)
        val ui = CastUiData(generation = 3, subTracks = listOf(track))
        val old = CastEvent.TrackLoadResult(7, false, false, 1)
        assertSame(ui, ui.finishTrack(old))
        assertSame(ui, ui.finishTrack(old.copy(isAudio = true, generation = 3)))
        assertTrue(ui.finishTrack(old.copy(generation = 3)).subTracks.single().error)
    }
}
