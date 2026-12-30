package eu.kanade.presentation.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import eu.kanade.presentation.theme.palette.Seeds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.UUID

internal data class WallpaperRevision(val id: String, val images: WallpaperImages, val seeds: Seeds)

internal data class WallpaperState(
    val revision: WallpaperRevision? = null,
    val damaged: Boolean = false,
    val loaded: Boolean = false,
) {
    fun needsRecovery(expected: Boolean) = loaded && revision == null && (damaged || expected)
}

/** The local pointer is deliberately outside preferences, including restored preferences. */
internal class WallpaperStore(private val directory: () -> File) {
    private val root by lazy { directory() }
    private val pointer get() = File(root, "active")
    private val lock = Mutex()
    private val current = MutableStateFlow(WallpaperState())
    val state = current.asStateFlow()

    private suspend fun <T> onDisk(block: () -> T) = withContext(Dispatchers.IO) {
        lock.withLock {
            block()
        }
    }

    suspend fun prepare(context: Context, uri: Uri?): WallpaperImages? {
        if (uri == null) return null
        require(uri.scheme == "content")
        return onDisk {
            check(root.isDirectory || root.mkdirs())
            requireNotNull(context.contentResolver.openInputStream(uri)).use { prepareWallpaper(it, root) }
        }
    }

    suspend fun refresh() = onDisk {
        try {
            check(root.isDirectory || root.mkdirs())
            val active = if (pointer.exists()) {
                require(pointer.length() in 1..512)
                read(pointer.readLines(), current.value.revision)
            } else {
                null
            }
            current.value = WallpaperState(active, loaded = true)
            clean(active?.id)
        } catch (_: Exception) {
            current.value = WallpaperState(damaged = true, loaded = true)
        }
    }

    suspend fun apply(images: WallpaperImages) = onDisk {
        check(root.isDirectory || root.mkdirs())
        val id = UUID.randomUUID().toString()
        val revision = File(root, id)
        check(revision.mkdir())
        val pending = File(root, "pending")
        try {
            val manifest = mutableListOf(id)
            val bitmaps = listOf(images.sharp, images.preview, images.blur)
            for ((index, name) in names.withIndex()) {
                val target = File(revision, name)
                target.outputStream().use { stream ->
                    check(bitmaps[index].compress(Bitmap.CompressFormat.JPEG, if (index == 0) 92 else 88, stream))
                    stream.fd.sync()
                }
                manifest += checksum(target)
            }
            pending.outputStream().use {
                it.write(manifest.joinToString("\n").toByteArray())
                it.fd.sync()
            }
            check(pending.readLines() == manifest)
            val verified = read(manifest, null)
            // One same-directory rename publishes all three verified files together.
            if (!pending.renameTo(pointer)) throw IOException("Cannot publish wallpaper")
            current.value = WallpaperState(verified, loaded = true)
        } finally {
            if (current.value.revision?.id != id) revision.deleteRecursively()
            pending.delete()
        }
        clean(id)
    }

    suspend fun clear() = onDisk {
        if (pointer.exists() && !pointer.delete()) throw IOException("Cannot remove wallpaper")
        current.value = WallpaperState(loaded = true)
        clean(null)
    }

    private fun read(manifest: List<String>, cached: WallpaperRevision?): WallpaperRevision {
        require(manifest.size == 4)
        val id = manifest.first()
        require(UUID.fromString(id).toString() == id)
        val dir = File(root, id)
        val files = names.map { File(dir, it) }
        files.forEachIndexed { i, file -> require(checksum(file) == manifest[i + 1]) }
        if (cached?.id == id) return cached
        fun decode(index: Int, width: Int, height: Int): Bitmap {
            val path = files[index].path
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            require(bounds.outWidth == width && bounds.outHeight == height && bounds.outMimeType == "image/jpeg")
            return requireNotNull(BitmapFactory.decodeFile(path))
        }
        val images =
            WallpaperImages(decode(0, WALLPAPER_WIDTH, WALLPAPER_HEIGHT), decode(1, 270, 602), decode(2, 180, 401))
        return WallpaperRevision(id, images, wallpaperSeeds(images.preview))
    }

    private fun checksum(file: File): String {
        require(file.length() in 4..16_777_216)
        RandomAccessFile(file, "r").use {
            it.seek(it.length() - 2)
            require(it.readUnsignedShort() == 0xffd9)
        }
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use {
            val buffer = ByteArray(65536)
            while (true) {
                val count = it.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun clean(keep: String?) {
        root.listFiles()?.forEach { file ->
            if (file.name == keep || file == pointer) return@forEach
            if (file.name == "pending" || (file.name.startsWith("import-") && file.extension == "tmp")) {
                file.delete()
            } else if (file.isDirectory && file.name.matches(revisionName)) {
                file.deleteRecursively()
            }
        }
    }

    companion object {
        private val revisionName = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        private val names = listOf("sharp.jpg", "preview.jpg", "blur.jpg")
        private var instance: WallpaperStore? = null

        @Synchronized
        fun get(context: Context): WallpaperStore {
            val app = context.applicationContext
            return instance ?: WallpaperStore { File(app.noBackupFilesDir, "modern-wallpaper") }
                .also { instance = it }
        }
    }
}
