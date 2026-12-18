package eu.kanade.tachiyomi.data.cache

import android.graphics.BitmapFactory
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

internal fun File.replaceArtwork(input: InputStream) {
    val pending = File.createTempFile("art-", ".tmp", parentFile)
    try {
        pending.outputStream().use { input.copyTo(it) }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(pending.path, options)
        val size = maxOf(options.outWidth, options.outHeight)
        if (size <= 0) throw IOException("Missing artwork dimensions")
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (size / options.inSampleSize > 512) options.inSampleSize *= 2
        val preview = BitmapFactory.decodeFile(pending.path, options) ?: throw IOException("Unreadable artwork")
        preview.recycle()
        Files.move(pending.toPath(), toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    } finally {
        pending.delete()
    }
}
