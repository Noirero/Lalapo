package eu.kanade.presentation.anime

import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.ui.anime.AnimeViewModel
import eu.kanade.tachiyomi.ui.anime.resetDetailsFilters
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.source.model.StubSource

class DetailsFiltersTest {
    @Test
    fun `reset waits for each flag write and preserves sorting and display settings`() = runTest {
        val model = mockk<AnimeViewModel>()
        val flags = Anime.EPISODE_SORT_ASC or Anime.EPISODE_DISPLAY_NUMBER
        val grid = Anime.SEASON_SORT_ASC or Anime.SEASON_GRID_DISPLAY_MODE_MASK
        for (type in FetchType.entries) {
            val original = Anime.create().copy(
                fetchType = type,
                episodeFlags = flags or Anime.EPISODE_SHOW_UNSEEN or Anime.EPISODE_SHOW_BOOKMARKED,
                seasonFlags = grid or Anime.SEASON_SHOW_STARTED or Anime.SEASON_SHOW_COMPLETED,
            )
            val state = MutableStateFlow(
                AnimeViewModel.State.Success(
                    original,
                    StubSource(12, "en", "Fixture"),
                    false,
                    emptyList(),
                    emptyList(),
                    setOf("A"),
                    setOf("A"),
                ),
            )
            every { model.state } returns state
            fun write(change: (Anime) -> Anime) {
                val snapshot = state.value
                launch {
                    delay(20)
                    state.value = snapshot.copy(anime = change(snapshot.anime))
                }
            }
            every { model.setUnseenFilter(TriState.DISABLED) } answers {
                write { it.copy(episodeFlags = it.episodeFlags and Anime.EPISODE_UNSEEN_MASK.inv()) }
            }
            every { model.setBookmarkedFilter(TriState.DISABLED) } answers {
                write { it.copy(episodeFlags = it.episodeFlags and Anime.EPISODE_BOOKMARKED_MASK.inv()) }
            }
            every { model.setSeasonStartedFilter(TriState.DISABLED) } answers {
                write { it.copy(seasonFlags = it.seasonFlags and Anime.SEASON_STARTED_MASK.inv()) }
            }
            every { model.setSeasonCompletedFilter(TriState.DISABLED) } answers {
                write { it.copy(seasonFlags = it.seasonFlags and Anime.SEASON_COMPLETED_MASK.inv()) }
            }
            every { model.setExcludedScanlators(emptySet()) } answers {
                state.value = state.value.copy(excludedScanlators = emptySet())
            }
            assertTrue(model.resetDetailsFilters())
            if (type == FetchType.Episodes) {
                assertEquals(original.copy(episodeFlags = flags), state.value.anime)
                assertTrue(state.value.excludedScanlators.isEmpty())
            } else {
                assertEquals(original.copy(seasonFlags = grid), state.value.anime)
            }
        }
    }
}
