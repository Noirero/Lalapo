package eu.kanade.tachiyomi.data.backup.restore

import eu.kanade.tachiyomi.data.backup.models.BackupAnime
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SeasonParentsTest {
    @Test
    fun `two devices using the same ID cannot adopt each other's seasons`() = runTest {
        val other = BackupAnime(1, "/q", id = 17)
        val parent = BackupAnime(1, "/p", id = 17)
        val child = BackupAnime(1, "/p/1", id = 21, parentId = 17)
        for (snapshot in listOf(listOf(child, parent), listOf(child))) {
            val (local, remote) = SeasonParents.forMerge(listOf(other), snapshot)
            val season = remote.first()
            val resolved = SeasonParents(local + remote).resolve(season) { if (it.url == "/p") 42L else 17L }
            assertEquals(if (parent in snapshot) 42L else null, resolved)
            assertNull(SeasonParents(local + season).resolve(season) { error("filtered parent") })
        }
    }

    @Test
    fun `resolve by destination identity across chunks and retry after rollback`() = runTest {
        val parent = BackupAnime(1, "/parent", id = 17)
        val season = BackupAnime(1, "/season", id = 20, parentId = 17)
        val filler = List(99) { BackupAnime(1, "/old/$it") }
        for (order in listOf(listOf(parent, season), listOf(season, parent))) {
            val entries = filler + order
            val parents = SeasonParents(entries)
            val chunks = parents.rootsFirst(entries).chunked(100)
            assertEquals(parent, chunks.first().last())
            assertEquals(season, chunks.last().single())
            assertEquals(42L, parents.resolve(season) { if (it.url == "/parent") 42L else 17L })
            assertEquals(43L, parents.resolve(season) { 43L })
            assertNull(parents.resolve(filler.first()) { error("null IDs are not links") })
        }
        for (roots in listOf(emptyList(), listOf(parent.copy(source = 2)), listOf(parent, parent.copy(url = "/q")))) {
            assertNull(SeasonParents(roots + season).resolve(season) { error("ambiguous link") })
        }
    }
}
