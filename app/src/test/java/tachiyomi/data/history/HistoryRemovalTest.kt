package tachiyomi.data.history

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import tachiyomi.data.Database
import tachiyomi.domain.history.interactor.RemoveHistory
import tachiyomi.domain.history.model.HistoryWithRelations

class HistoryRemovalTest {
    @Test
    fun `every removal scope reports a rejected write`() = runTest {
        val db = mockk<Database>()
        val error = IllegalStateException("write rejected")
        coEvery { db.historyQueries.resetHistoryById(1L) } throws error
        coEvery { db.historyQueries.resetHistoryByAnimeId(2L) } throws error
        coEvery { db.historyQueries.removeAllHistory() } throws error
        val history = mockk<HistoryWithRelations>()
        coEvery { history.id } returns 1L
        val remove = RemoveHistory(HistoryRepositoryImpl(db))

        assertFalse(remove.await(history))
        assertFalse(remove.await(2L))
        assertFalse(remove.awaitAll())
    }
}
