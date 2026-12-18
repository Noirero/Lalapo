package eu.kanade.tachiyomi.data.backup.restore

import eu.kanade.tachiyomi.data.backup.models.BackupAnime

internal class SeasonParents(entries: List<BackupAnime>) {
    private val byId = entries.filter { it.id != null }.groupBy { it.source to it.id }

    fun rootsFirst(entries: List<BackupAnime>): List<BackupAnime> {
        val (roots, seasons) = entries.partition { it.parentId == null }
        return roots + seasons
    }

    private fun parentOf(season: BackupAnime): BackupAnime? {
        val id = season.parentId ?: return null
        val parent = byId[season.source to id]?.singleOrNull() ?: return null
        if (parent.parentId != null || parent.url == season.url) return null
        return parent
    }

    suspend fun resolve(season: BackupAnime, lookup: suspend (BackupAnime) -> Long?): Long? {
        val parent = parentOf(season) ?: return null
        // Resolve inside the current transaction: IDs from a rolled-back batch are invalid.
        return lookup(parent)
    }

    companion object {
        // Resolve each device's references before combining IDs from unrelated databases.
        fun forMerge(
            local: List<BackupAnime>,
            remote: List<BackupAnime>,
        ): Pair<List<BackupAnime>, List<BackupAnime>> {
            if (local.none { it.parentId != null } && remote.none { it.parentId != null }) return local to remote
            val ids = mutableMapOf<Pair<Long, String>, Long>()
            fun idFor(entry: BackupAnime) = ids.getOrPut(entry.source to entry.url) { ids.size + 1L }

            fun remap(entries: List<BackupAnime>): List<BackupAnime> {
                val parents = SeasonParents(entries)
                return entries.map { entry ->
                    entry.copy(id = idFor(entry), parentId = parents.parentOf(entry)?.let(::idFor))
                }
            }

            return remap(local) to remap(remote)
        }
    }
}
