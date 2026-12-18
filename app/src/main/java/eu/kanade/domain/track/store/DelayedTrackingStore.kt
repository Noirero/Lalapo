package eu.kanade.domain.track.store

import android.content.Context
import androidx.core.content.edit
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.domain.track.model.Track

@Inject
@SingleIn(AppScope::class)
class DelayedTrackingStore(context: Context) {

    /**
     * Preference file where queued tracking updates are stored.
     */
    private val preferences = context.getSharedPreferences("tracking_queue", Context.MODE_PRIVATE)

    @Synchronized
    fun add(track: Track, episode: Double) {
        val key = keyFor(track)
        if (episode > preferences.getFloat(key, 0f)) {
            preferences.edit { putFloat(key, episode.toFloat()) }
        }
    }

    @Synchronized
    fun remove(item: DelayedTrackingItem) {
        if (preferences.getFloat(item.key, 0f) <= item.lastEpisodeSeen.toFloat()) {
            preferences.edit { remove(item.key) }
        }
    }

    fun getItems(): List<DelayedTrackingItem> {
        return preferences.all.mapNotNull { (key, value) -> parse(key, value) }
    }

    data class DelayedTrackingItem(val key: String, val trackId: Long, val lastEpisodeSeen: Double) {
        fun matches(track: Track) = key == keyFor(track)
    }

    companion object {
        fun keyFor(track: Track) = "${track.id}:${track.animeId}:${track.trackerId}:${track.remoteId}"

        internal fun parse(key: String, value: Any?): DelayedTrackingItem? {
            // Legacy numeric keys may be anime IDs or track IDs. Never replay them by guessing.
            val parts = key.split(':')
            if (parts.size != 4 || parts.any { it.toLongOrNull() == null }) return null
            if (value !is Float || !value.isFinite() || value <= 0) return null
            return DelayedTrackingItem(key, parts.first().toLong(), value.toDouble())
        }
    }
}
