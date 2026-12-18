package eu.kanade.tachiyomi.data.cache

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files

class CustomArtworkTest {
    @Test
    fun interruptedOrInvalidReplacementPreservesReadableOriginalAndAllowsRetry() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "artwork").toFile()
        try {
            val target = File(directory, "cover")
            val original = image(10)
            target.replaceArtwork(original.inputStream())
            val interrupted = object : InputStream() {
                var remaining = 16
                override fun read(): Int {
                    if (remaining-- <= 0) throw IOException("Provider disconnected")
                    return 1
                }
            }
            for (stream in listOf(interrupted, byteArrayOf(1, 2, 3).inputStream())) {
                val result = runCatching { target.replaceArtwork(stream) }
                assertTrue(result.exceptionOrNull() is IOException)
                assertArrayEquals(original, target.readBytes())
                assertEquals(listOf("cover"), directory.list()?.toList())
            }
            target.replaceArtwork(image(20).inputStream())
            assertEquals(20, BitmapFactory.decodeFile(target.path).width)
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun image(width: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, 8, Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes))
        bitmap.recycle()
        return bytes.toByteArray()
    }
}
