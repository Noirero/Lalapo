package eu.kanade.tachiyomi.ui.browse.source.globalsearch

import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import tachiyomi.domain.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.source.service.SourceManager
import java.io.IOException
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class GlobalSearchTest {
    @Test
    fun `same-name sources finish together and only the failure is retried`() {
        fun source(sourceId: Long) = mockk<AnimeSource> {
            every { id } returns sourceId
            every { name } returns "Same"
            every { lang } returns "en"
            every { getFilterList() } returns AnimeFilterList()
        }
        val a = source(1)
        val b = source(2)
        val prefs = mockk<SourcePreferences>()
        every { prefs.enabledLanguages.get() } returns setOf("en")
        every { prefs.disabledSources.get() } returns emptySet()
        every { prefs.pinnedSources.get() } returns setOf("1", "2")
        every { prefs.globalSearchFilterState.changes() } returns flowOf(false)
        val manager = mockk<SourceManager>()
        every { manager.getAll() } returns listOf(a, b)
        val convert = mockk<NetworkToLocalAnime>()
        coEvery { convert(any<List<Anime>>()) } returns emptyList()
        val barrier = CyclicBarrier(2)
        val page = AnimesPage(emptyList(), false)
        coEvery { a.getSearchAnime(1, "title", any()) } coAnswers {
            barrier.await(5, TimeUnit.SECONDS)
            page
        }
        coEvery { b.getSearchAnime(1, "title", any()) } coAnswers {
            barrier.await(5, TimeUnit.SECONDS)
            throw IOException("offline")
        }
        Dispatchers.setMain(Dispatchers.Unconfined)
        try {
            val model = GlobalSearchViewModel("title", null, prefs, manager, mockk(), convert, mockk(), prefs)
            runBlocking {
                withTimeout(10000) {
                    model.state.first { it.progress == 2 && it.items[b] is SearchItemResult.Error }
                    coEvery { b.getSearchAnime(1, "title", any()) } returns page
                    model.search()
                    model.state.first { it.progress == 2 && it.items[b] is SearchItemResult.Success }
                }
            }
            coVerify(exactly = 1) { a.getSearchAnime(1, "title", any()) }
        } finally {
            Dispatchers.resetMain()
        }
    }
}
