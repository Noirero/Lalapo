package eu.kanade.tachiyomi.data.download.model

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Video
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okio.ByteString.Companion.encodeUtf8
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.episode.model.Episode

data class Download(
    val source: AnimeSource,
    val anime: Anime,
    val episode: Episode,
    // AY -->
    val target: Target = Target.Default,
    var video: Video? = null,
    val qualityKey: String? = video?.downloadQualityKey(),
    // <-- AY
) {

    @Transient
    private val _statusFlow = MutableStateFlow(State.NOT_DOWNLOADED)

    @Transient
    val statusFlow = _statusFlow.asStateFlow()
    var status: State
        get() = _statusFlow.value
        set(status) {
            _statusFlow.value = status
        }

    // AY -->
    @Transient
    private val progressStateFlow = MutableStateFlow(0)

    @Transient
    val progressFlow = progressStateFlow.asStateFlow()
    var progress: Int
        get() = progressStateFlow.value
        set(value) {
            progressStateFlow.value = value
        }
    // <-- AY

    enum class State(val value: Int) {
        NOT_DOWNLOADED(0),
        QUEUE(1),
        DOWNLOADING(2),
        DOWNLOADED(3),
        ERROR(4),
    }

    enum class Target {
        Default,
        Internal,
        External,
        ;

        fun usesInternal(externalDefault: Boolean): Boolean = when (this) {
            Default -> !externalDefault
            Internal -> true
            External -> false
        }
    }
}

// Stream URLs and headers can expire or contain credentials. Keep only a selector.
internal fun Video.downloadQualityKey(hosterName: String? = null): String =
    "${hosterName.orEmpty()}\u0000$videoTitle\u0000$resolution\u0000$bitrate".encodeUtf8().sha256().hex()
