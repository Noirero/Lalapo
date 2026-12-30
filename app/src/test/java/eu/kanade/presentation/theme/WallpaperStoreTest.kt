package eu.kanade.presentation.theme

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import eu.kanade.tachiyomi.data.cache.BackgroundCache
import eu.kanade.tachiyomi.data.cache.CoverCache
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
class WallpaperStoreTest {
    @get:Rule
    val temporary = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val root by lazy { temporary.newFolder("modern-wallpaper") }
    private val store = WallpaperStore { root }

    private fun encoded(color: Int, w: Int = 96, h: Int = 180): ByteArray {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        return ByteArrayOutputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            it.toByteArray()
        }
    }

    private fun prepare(color: Int) = prepareWallpaper(encoded(color).inputStream(), root)
    private fun snapshot() = root.walkTopDown().filter { it.isFile }.associate {
        it.relativeTo(root).path to it.readBytes().contentHashCode()
    }

    @Test
    fun previewReplaceReloadAndClearLeaveAnimeArtworkAlone() = runBlocking {
        val otherFiles = listOf(
            BackgroundCache(context).getCustomBackgroundFile(42),
            CoverCache(context).getCustomCoverFile(42),
            File(context.filesDir, "local/anime/cover.png"),
        )
        otherFiles.forEach {
            it.parentFile!!.mkdirs()
            it.writeText("original ${it.path}")
        }
        fun isolated() = otherFiles.forEach { assertEquals("original ${it.path}", it.readText()) }
        val first = prepare(Color.RED)
        assertNull(store.state.value.revision)
        assertTrue(snapshot().isEmpty())
        store.apply(first)
        val active = requireNotNull(store.state.value.revision)
        assertTrue(active.seeds.primary.red > 0.95f)
        assertEquals(1080, active.images.sharp.width)
        assertEquals(2408, active.images.sharp.height)
        assertEquals(270, active.images.preview.width)
        assertEquals(401, active.images.blur.height)
        isolated()
        val next = prepare(Color.GREEN)
        assertSame(active, store.state.value.revision)
        store.apply(next)
        isolated()
        val replacement = requireNotNull(store.state.value.revision)
        assertNotEquals(active.id, replacement.id)
        assertFalse(File(root, active.id).exists())
        assertEquals(4, snapshot().size)
        store.refresh()
        assertSame(replacement, store.state.value.revision)
        val reopened = WallpaperStore { root }
        reopened.refresh()
        assertEquals(replacement.seeds, reopened.state.value.revision?.seeds)
        assertFalse(reopened.state.value.needsRecovery(expected = true))
        reopened.clear()
        assertTrue(snapshot().isEmpty())
        assertNull(reopened.state.value.revision)
        assertTrue(reopened.state.value.needsRecovery(expected = true))
        assertFalse(reopened.state.value.needsRecovery(expected = false))
        isolated()
    }

    @Test
    fun sampledInputAndOversizedProviderAreBounded() {
        val sampled = prepareWallpaper(encoded(Color.RED, 4200, 480).inputStream(), root)
        assertEquals(Color.RED, sampled.sharp.getPixel(540, 1204))
        val oversized = object : InputStream() {
            var bytes = 0
            override fun read(): Int = error("Unexpected single-byte read")
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                bytes += length
                check(bytes <= 33 * 1024 * 1024)
                return length
            }
        }
        val failure = runCatching { prepareWallpaper(oversized, root) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(oversized.bytes in (32 * 1024 * 1024 + 1)..(32 * 1024 * 1024 + 65536))
        assertTrue(snapshot().isEmpty())
    }

    @Test
    fun badInputsCancellationAndInterruptedWritesKeepTheVerifiedRevision() = runBlocking {
        store.apply(prepare(Color.BLUE))
        val before = snapshot()
        val active = store.state.value.revision
        assertNull(store.prepare(context, null))
        for (bytes in listOf(
            "not an image".toByteArray(),
            encoded(Color.BLUE).copyOf(16),
            encoded(Color.TRANSPARENT),
            encoded(0x7FFF0000),
            encoded(Color.RED, 2000, 10),
        )) {
            assertTrue(runCatching { prepareWallpaper(bytes.inputStream(), root) }.isFailure)
            assertEquals(before, snapshot())
        }
        // Fail while writing the second file, then fail verification after all three writes.
        val candidate = prepare(Color.RED)
        val broken = Bitmap.createBitmap(270, 602, Bitmap.Config.ARGB_8888).also { it.recycle() }
        for (invalid in listOf(candidate.copy(preview = broken), candidate.copy(blur = candidate.preview))) {
            assertTrue(runCatching { store.apply(invalid) }.isFailure)
            assertEquals(before, snapshot())
            store.refresh()
            assertSame(active, store.state.value.revision)
        }
    }

    @Test
    fun damagedOrMissingDerivativesInvalidateEvenAWarmCache() = runBlocking {
        val original = prepare(Color.WHITE)
        store.apply(original)
        val folder = File(root, requireNotNull(store.state.value.revision).id)
        for (file in folder.listFiles()!!) {
            val bytes = file.readBytes()
            file.writeBytes(bytes.copyOf().also { it[it.size / 2] = it[it.size / 2].inc() })
            store.refresh()
            assertTrue(store.state.value.needsRecovery(expected = false))
            file.delete()
            store.refresh()
            assertNull(store.state.value.revision)
            file.writeBytes(bytes)
            store.refresh()
            assertFalse(store.state.value.damaged)
        }
    }

    @Test
    fun exifRotationAndCenteredCropAreAppliedToPreviewAndSharpImage() {
        val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.GREEN)
        canvas.drawRect(0f, 45f, 160f, 195f, Paint().apply { color = Color.RED })
        canvas.drawRect(160f, 45f, 320f, 195f, Paint().apply { color = Color.BLUE })
        val source = temporary.newFile("rotate.jpg")
        source.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 98, it)) }
        ExifInterface(source.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val result = source.inputStream().use { prepareWallpaper(it, root) }
        for (image in listOf(result.sharp, result.preview, result.blur)) {
            assertTrue(Color.red(image.getPixel(image.width / 2, image.height / 4)) > 220)
            assertTrue(Color.blue(image.getPixel(image.width / 2, image.height * 3 / 4)) > 220)
            assertTrue(Color.green(image.getPixel(image.width / 2, image.height / 4)) < 20)
        }
    }
}
