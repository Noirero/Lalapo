package tachiyomi.cast

import androidx.compose.runtime.Stable

@Stable
data class CastState(
    val isConnected: Boolean = false,
    val deviceName: String? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val position: Long = 0L,
    val durationMs: Long = 0L,
    val hasLoadedVideo: Boolean = false,
    val isLoading: Boolean = false,
    val generation: Long = 0,
    val lastLoadedSubId: Long = -1L,
    val lastLoadedAudioId: Long = -1L,

    val volume: Double = 1.0,
    val muted: Boolean = false,
    val speed: Double = 1.0,
) {
    fun beginLoad() = copy(
        generation = generation + 1,
        isLoading = true,
        hasLoadedVideo = false,
        playing = false,
        buffering = false,
        lastLoadedAudioId = -1,
        lastLoadedSubId = -1,
    )

    fun finishLoad(request: Long, success: Boolean): CastState {
        if (generation != request || !isLoading) return this
        return copy(isLoading = false, hasLoadedVideo = success, buffering = false)
    }

    fun selectedTracks(id: Long, audio: Boolean): LongArray {
        val audioId = if (audio) id else lastLoadedAudioId
        val subId = if (audio) lastLoadedSubId else id
        return listOf(audioId, subId).filter { it >= 0 }.distinct().toLongArray()
    }
}
