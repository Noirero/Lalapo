package eu.kanade.tachiyomi.data.backup.restore

import eu.kanade.tachiyomi.data.backup.models.BackupAnime

internal class SeasonParents(entries: List<BackupAnime>) {
    private val byId = entries.filter { it.id != null }.groupBy { it.source to it.id }

    fun rootsFirst(entries: List<BackupAnime>): List<BackupAnime> {
        val (roots, seasons) = entries.partition { it.parentId == null }
        return roots + seasons
    }

    suspend fun resolve(season: BackupAnime, lookup: suspend (BackupAnime) -> Long?): Long? {
        val id = season.parentId ?: return null
        val parent = byId[season.source to id]?.singleOrNull() ?: return null
        if (parent.parentId != null || parent.url == season.url) return null
        // Resolve inside the current transaction: IDs from a rolled-back batch are invalid.
        return lookup(parent)
    }
}
