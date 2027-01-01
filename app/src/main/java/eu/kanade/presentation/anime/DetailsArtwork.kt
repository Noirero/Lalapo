package eu.kanade.presentation.anime

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.size.Scale
import coil3.size.Size
import coil3.transform.Transformation
import eu.kanade.presentation.theme.ModernBlurredWallpaperCache
import eu.kanade.presentation.theme.artworkWash
import eu.kanade.tachiyomi.data.coil.useBackground
import tachiyomi.domain.anime.model.Anime

// Coil caches this small, software-decoded image separately from the unmodified cover.
internal object DetailsBlur : Transformation() {
    override val cacheKey = "details-blur-4x2"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val longest = maxOf(input.width, input.height)
        val small = if (longest <= 480) {
            input
        } else {
            Bitmap.createScaledBitmap(
                input,
                (input.width * 480 / longest).coerceAtLeast(1),
                (input.height * 480 / longest).coerceAtLeast(1),
                true,
            )
        }
        return ModernBlurredWallpaperCache.boxBlur(small, radius = 4, passes = 2)
    }
}

@Composable
internal fun DetailsArtwork(anime: Anime) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val wash = remember(colors) { colors.artworkWash() }
    Box(Modifier.fillMaxSize().background(colors.surface.copy(alpha = 1f))) {
        key(anime.id, anime.backgroundUrl, anime.backgroundLastModified, anime.thumbnailUrl, anime.coverLastModified) {
            var cover by remember { mutableStateOf(false) }
            key(cover) {
                val request = remember(context) {
                    ImageRequest.Builder(context).data(anime).useBackground(!cover)
                        .allowHardware(false).size(480, 480).scale(Scale.FIT).transformations(DetailsBlur).build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                    onError = { cover = true },
                )
            }
        }
        Box(Modifier.matchParentSize().background(wash))
    }
}

@Composable
internal fun DetailsSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.extraLarge,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = shape,
        color = colors.surfaceContainer.copy(alpha = 0.86f),
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.55f)),
        content = content,
    )
}
