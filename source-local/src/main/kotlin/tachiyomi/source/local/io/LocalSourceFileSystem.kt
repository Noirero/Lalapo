package tachiyomi.source.local.io

import android.content.Context
import android.provider.DocumentsContract
import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.domain.storage.service.StorageManager
import java.io.IOException

@Inject
@SingleIn(AppScope::class)
class LocalSourceFileSystem(
    private val storageManager: StorageManager,
) {

    fun getBaseDirectory(): UniFile? {
        return storageManager.getLocalSourceDirectory()
    }

    fun getFilesInBaseDirectory(): List<UniFile> {
        return getBaseDirectory()?.listFiles().orEmpty().toList()
    }

    fun getAnimeDirectory(name: String): UniFile? {
        return getBaseDirectory()
            ?.findFile(name)
            ?.takeIf { it.isDirectory }
    }

    fun getFilesInAnimeDirectory(name: String): List<UniFile> {
        return getAnimeDirectory(name)?.listFiles().orEmpty().toList()
    }

    fun listForRefresh(context: Context, name: String): List<UniFile> {
        val directory = getAnimeDirectory(name) ?: throw IOException("Local directory unavailable")
        val files = directory.listFiles()?.toList() ?: throw IOException("Cannot list local directory")
        val uri = directory.uri
        if (DocumentsContract.isTreeUri(uri)) {
            // UniFile swallows provider errors and can return an empty or partial listing.
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getDocumentId(uri))
            val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val ids = files.map { DocumentsContract.getDocumentId(it.uri) }.toMutableSet()
            context.contentResolver.query(children, columns, null, null, null)?.use { cursor ->
                if (cursor.extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                    cursor.extras.containsKey(DocumentsContract.EXTRA_ERROR)
                ) {
                    throw IOException("Local listing incomplete")
                }
                while (cursor.moveToNext()) {
                    if (!ids.remove(cursor.getString(0))) throw IOException("Local listing changed")
                }
                if (ids.isNotEmpty()) throw IOException("Local listing changed")
            } ?: throw IOException("Cannot verify local listing")
        }
        if (files.any { it.name == null }) throw IOException("Missing local file name")
        return files
    }
}
