package tachiyomi.data.source

import androidx.paging.PagingSource.LoadParams
import androidx.paging.PagingSource.LoadResult
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.anime.repository.AnimeRepository

class SourcePageRetryTest {
    @Test
    fun `retry after rollback includes the missing page but not earlier or duplicate titles`() = runTest {
        fun entry(path: String) = SAnime.create().apply {
            url = path
            title = path
        }
        val source = mockk<AnimeSource>()
        every { source.id } returns 1L
        coEvery { source.getPopularAnime(1) } returns AnimesPage(listOf(entry("a")), true)
        coEvery { source.getPopularAnime(2) } returns AnimesPage(listOf("a", "b", "b", "c").map(::entry), false)
        val repository = mockk<AnimeRepository>()
        var writes = 0
        coEvery { repository.insertNetworkAnime(any()) } answers {
            if (++writes == 2) error("transaction failed")
            firstArg<List<Anime>>()
        }
        val pager = SourcePopularPagingSource(source, NetworkToLocalAnime(repository))
        val first = pager.load(LoadParams.Refresh(null, 3, false)) as LoadResult.Page
        assertEquals(listOf("a"), first.data.map { it.url })
        val next = LoadParams.Append(checkNotNull(first.nextKey), 3, false)
        assertTrue(pager.load(next) is LoadResult.Error)
        val retry = pager.load(next) as LoadResult.Page
        assertEquals(listOf("b", "c"), retry.data.map { it.url })
    }
}
