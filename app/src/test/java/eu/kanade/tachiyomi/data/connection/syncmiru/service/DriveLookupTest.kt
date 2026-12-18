package eu.kanade.tachiyomi.data.connection.syncmiru.service

import com.google.api.services.drive.model.File
import com.google.api.services.drive.model.FileList
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.IOException

class DriveLookupTest {
    private val name = "Lalapo_sync.proto.gz"

    private fun page(mime: String) = FileList().setFiles(
        listOf(File().setName(name).setId("a").setVersion(5L).setMimeType(mime)),
    )

    @Test
    fun `all pages must agree on one known archive`() {
        for (mime in listOf("application/x-gzip", "application/octet-stream", "application/gzip")) {
            val result = findSyncFile(name) {
                if (it == null) FileList().setFiles(emptyList()).setNextPageToken("2") else page(mime)
            }
            assertEquals(DriveSnapshot("a", 5), result)
        }
        assertThrows(IllegalStateException::class.java) {
            findSyncFile(name) { page("application/x-gzip").setNextPageToken(if (it == null) "2" else null) }
        }
        assertThrows(IllegalStateException::class.java) { findSyncFile(name) { page("text/plain") } }
    }

    @Test
    fun `failed or partial searches are not an empty folder`() {
        assertNull(findSyncFile(name) { FileList().setFiles(emptyList()) })
        assertThrows(IOException::class.java) {
            findSyncFile(name) {
                if (it == null) page("application/octet-stream").setNextPageToken("2") else throw IOException()
            }
        }
        assertThrows(IllegalStateException::class.java) {
            findSyncFile(name) { FileList().setFiles(emptyList()).setIncompleteSearch(true) }
        }
    }
}
