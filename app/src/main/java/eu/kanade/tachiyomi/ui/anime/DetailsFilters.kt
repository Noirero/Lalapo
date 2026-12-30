package eu.kanade.tachiyomi.ui.anime

import eu.kanade.tachiyomi.animesource.model.FetchType
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.anime.model.Anime

/** Each existing setter writes the whole flag word. Wait for its readback before changing the next bit. */
internal suspend fun AnimeViewModel.resetDetailsFilters(): Boolean {
    val updates = state.filterIsInstance<AnimeViewModel.State.Success>()
    val current = updates.first()
    suspend fun clear(flag: (Anime) -> Long, set: (TriState) -> Unit) {
        if (flag(updates.first().anime) == Anime.SHOW_ALL) return
        set(TriState.DISABLED)
        updates.first { flag(it.anime) == Anime.SHOW_ALL }
    }
    return withTimeoutOrNull(10_000) {
        if (current.anime.fetchType == FetchType.Seasons) {
            clear(Anime::seasonDownloadedFilterRaw, ::setSeasonDownloadedFilter)
            clear(Anime::seasonUnseenFilterRaw, ::setSeasonUnseenFilter)
            clear(Anime::seasonStartedFilterRaw, ::setSeasonStartedFilter)
            clear(Anime::seasonCompletedFilterRaw, ::setSeasonCompletedFilter)
            clear(Anime::seasonBookmarkedFilterRaw, ::setSeasonBookmarkedFilter)
            clear(Anime::seasonFillermarkedFilterRaw, ::setSeasonFillermarkedFilter)
        } else {
            clear(Anime::downloadedFilterRaw, ::setDownloadedFilter)
            clear(Anime::unseenFilterRaw, ::setUnseenFilter)
            clear(Anime::bookmarkedFilterRaw, ::setBookmarkedFilter)
            clear(Anime::fillermarkedFilterRaw, ::setFillermarkedFilter)
            if (current.scanlatorFilterActive) {
                setExcludedScanlators(emptySet())
                updates.first { !it.scanlatorFilterActive }
            }
        }
        true
    } ?: false
}
