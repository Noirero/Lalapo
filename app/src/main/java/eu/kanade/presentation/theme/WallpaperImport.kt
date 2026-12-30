package eu.kanade.presentation.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import eu.kanade.presentation.theme.palette.Seeds
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class WallpaperImages(val sharp: Bitmap, val preview: Bitmap, val blur: Bitmap)

internal const val WALLPAPER_WIDTH = 1080
internal const val WALLPAPER_HEIGHT = 2408

/** Snapshot the provider once. Bounds, EXIF and pixels must all describe the same bytes. */
internal fun prepareWallpaper(input: InputStream, directory: File): WallpaperImages {
    val file = File.createTempFile("import-", ".tmp", directory)
    try {
        file.outputStream().use { output ->
            val buffer = ByteArray(65536)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= 32 * 1024 * 1024)
                output.write(buffer, 0, count)
            }
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        val w = options.outWidth
        val h = options.outHeight
        require(w in 1..16384 && h in 1..16384 && w.toLong() * h <= 100_000_000)
        require(maxOf(w, h) <= 10 * minOf(w, h))
        if (options.outMimeType == "image/jpeg") {
            // BitmapFactory can otherwise return an apparently successful, partially gray decode.
            RandomAccessFile(file, "r").use {
                it.seek(it.length() - 2)
                require(it.readUnsignedShort() == 0xffd9)
            }
        }
        val orientation = ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
        options.inJustDecodeBounds = false
        options.inPreferredConfig = Bitmap.Config.ARGB_8888
        options.inSampleSize = 1
        while (w.toLong() * h / options.inSampleSize / options.inSampleSize > 6_000_000 ||
            maxOf(w, h) / options.inSampleSize > 4096
        ) {
            options.inSampleSize *= 2
        }
        val source = requireNotNull(BitmapFactory.decodeFile(file.path, options))
        val sharp = try {
            cropWallpaper(source, orientation)
        } finally {
            source.recycle()
        }
        val preview = Bitmap.createScaledBitmap(sharp, 270, 602, true)
        val small = Bitmap.createScaledBitmap(sharp, 180, 401, true)
        val blur = ModernBlurredWallpaperCache.boxBlur(small, radius = 9, passes = 2)
        small.recycle()
        return WallpaperImages(sharp, preview, blur)
    } finally {
        file.delete()
    }
}

/** Apply all eight EXIF transforms and center crop in one draw, without a full rotated copy. */
private fun cropWallpaper(source: Bitmap, orientation: Int): Bitmap {
    val w = source.width
    val h = source.height
    if (source.hasAlpha()) {
        val row = IntArray(w)
        for (y in 0 until h) {
            source.getPixels(row, 0, w, 0, y, w, 1)
            require(row.all { it ushr 24 == 255 })
        }
    }
    val swap = orientation in 5..8
    val scale = maxOf(
        WALLPAPER_WIDTH.toFloat() / (if (swap) h else w),
        WALLPAPER_HEIGHT.toFloat() / (if (swap) w else h),
    )
    val transform = Matrix().apply {
        setTranslate(-w / 2f, -h / 2f)
        when (orientation) {
            3, 4 -> postRotate(180f)
            5, 6 -> postRotate(90f)
            7, 8 -> postRotate(-90f)
        }
        val mirror = orientation == 2 || orientation == 4 || orientation == 5 || orientation == 7
        postScale(if (mirror) -scale else scale, scale)
        postTranslate(WALLPAPER_WIDTH / 2f, WALLPAPER_HEIGHT / 2f)
    }
    val result = Bitmap.createBitmap(WALLPAPER_WIDTH, WALLPAPER_HEIGHT, Bitmap.Config.ARGB_8888)
    Canvas(result).drawBitmap(source, transform, Paint(Paint.FILTER_BITMAP_FLAG))
    return result
}

/** Miyorare's 18 hue families, with a neutral fallback for predominantly grayscale artwork. */
internal fun wallpaperSeeds(preview: Bitmap): Seeds {
    val sample = Bitmap.createScaledBitmap(preview, 72, 160, true)
    val pixels = IntArray(sample.width * sample.height)
    sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
    if (sample !== preview) sample.recycle()
    val hsl = FloatArray(3)
    val weight = FloatArray(18)
    val channels = Array(18) { FloatArray(3) }
    val average = IntArray(3)
    var chromatic = 0
    for (pixel in pixels) {
        for (i in 0..2) average[i] += pixel shr (16 - i * 8) and 255
        ColorUtils.colorToHSL(pixel, hsl)
        if (hsl[1] < 0.14f || hsl[2] !in 0.08f..0.94f) continue
        chromatic++
        val bucket = (hsl[0] / 20f).toInt().coerceIn(0, 17)
        val importance = (0.22f + hsl[1] * 0.78f) * (1f - abs(hsl[2] - 0.55f) * 0.65f)
        weight[bucket] += importance
        for (i in 0..2) channels[bucket][i] += (pixel shr (16 - i * 8) and 255) * importance
    }
    if (chromatic < pixels.size / 5) {
        val neutral = Color(average[0] / pixels.size, average[1] / pixels.size, average[2] / pixels.size)
        return Seeds(neutral, neutral, neutral)
    }
    val selected = mutableListOf<Int>()
    for (bucket in weight.indices.sortedByDescending { weight[it] }) {
        if (weight[bucket] == 0f || selected.size == 3) break
        if (selected.all { abs(it - bucket) in 2..16 }) selected += bucket
    }
    val colors = selected.map { bucket ->
        fun channel(i: Int) = (channels[bucket][i] / weight[bucket]).roundToInt().coerceIn(0, 255)
        android.graphics.Color.rgb(channel(0), channel(1), channel(2))
    }
    fun companion(shift: Float): Color {
        ColorUtils.colorToHSL(colors.first(), hsl)
        hsl[0] = (hsl[0] + shift) % 360f
        hsl[1] = maxOf(hsl[1], 0.46f)
        hsl[2] = hsl[2].coerceIn(0.44f, 0.64f)
        return Color(ColorUtils.HSLToColor(hsl))
    }
    return Seeds(
        Color(colors.first()),
        colors.getOrNull(1)?.let { Color(it) } ?: companion(52f),
        colors.getOrNull(2)?.let { Color(it) } ?: companion(205f),
    )
}
