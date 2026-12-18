package eu.kanade.tachiyomi.ui.player

import androidx.lifecycle.SavedStateHandle
import eu.kanade.tachiyomi.data.database.models.Episode

internal class PlaybackProgressSession(
    private val savedState: SavedStateHandle,
    private val privateSessionEnabled: () -> Boolean,
) {
    var resumePosition: Long?
        get() = savedState["episode_position"]
        set(value) {
            savedState["episode_position"] = value
        }

    fun start(episodeId: Long, restoring: Boolean): Boolean {
        if (!restoring) savedState.remove<Long>(PRIVATE_EPISODE)
        return allowsRecording(episodeId)
    }

    fun recordPosition(episode: Episode, position: Int, duration: Int): Boolean {
        if (!allowsRecording(checkNotNull(episode.id))) return false
        episode.last_second_seen = position * 1000L
        episode.total_seconds = duration * 1000L
        resumePosition = position.toLong()
        return true
    }

    fun allowsRecording(episodeId: Long): Boolean {
        if (privateSessionEnabled()) savedState[PRIVATE_EPISODE] = episodeId
        if (savedState.get<Long>(PRIVATE_EPISODE) != episodeId) return true

        // A later public save or process restore must not pick up this playback's private position.
        savedState.remove<Long>("episode_position")
        return false
    }

    private companion object {
        const val PRIVATE_EPISODE = "private_playback_episode_id"
    }
}
