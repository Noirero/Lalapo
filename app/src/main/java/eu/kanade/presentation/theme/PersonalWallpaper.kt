package eu.kanade.presentation.theme

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.theme.palette.contrastOn
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.presentation.core.components.material.SECONDARY_ALPHA
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

internal val LocalPersonalWallpaper = staticCompositionLocalOf<WallpaperRevision?> { null }
internal val LocalWallpaperSelection = staticCompositionLocalOf<PaletteSelection?> { null }

internal fun ModernVisualPalette.visiblePersonalWallpaper(revision: WallpaperRevision?) =
    revision?.takeIf { componentScheme != null && !wallpaperHidden }

@Composable
internal fun rememberWallpaperRevision(preferences: UiPreferences, privateSession: Boolean): WallpaperRevision? {
    val context = LocalContext.current
    val store = remember(context) { WallpaperStore.get(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(store, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { store.refresh() }
    }
    val state by store.state.collectAsState()
    val expected by preferences.wallpaperExpected.collectAsState()
    if (!privateSession && state.needsRecovery(expected)) {
        val notice = stringResource(AMMR.strings.wallpaper_reselect)
        LaunchedEffect(notice) { Toast.makeText(context, notice, Toast.LENGTH_LONG).show() }
    }
    return state.revision
}

/** Bound unpanelled Library text against either extreme. Other destinations also draw pageBackdrop. */
internal fun ColorScheme.wallpaperWash(sharp: Boolean): List<Color> {
    val base = background.copy(alpha = 1f)
    val dark = base.luminance() < 0.5f
    val amoled = base == Color.Black
    val minimum = if (sharp) {
        val worst = if (dark) Color.White else Color.Black
        // EmptyScreen dims its message. Discover and global search are transparent text buttons.
        // Check the composed pixels, leaving room for 8-bit rounding.
        val steps = (0..20).firstOrNull { step ->
            val fill = base.copy(alpha = step / 20f).compositeOver(worst)
            onBackground.copy(alpha = SECONDARY_ALPHA).compositeOver(fill).contrastOn(fill) >= 4.65f &&
                onSurface.contrastOn(fill.pressed(onSurface)) >= 4.65f &&
                onSurfaceVariant.contrastOn(fill) >= 4.65f &&
                primary.contrastOn(fill.pressed(primary)) >= 4.65f
        }
        (steps ?: 20) / 20f
    } else {
        0f
    }
    val stops = when {
        amoled -> listOf(0.34f, 0.58f, 0.86f)
        dark -> listOf(0.46f, 0.38f, 0.50f)
        else -> listOf(0.32f, 0.22f, 0.30f)
    }
    return stops.map { base.copy(alpha = maxOf(it, minimum)) }
}

@Composable
internal fun PersonalWallpaper(bitmap: Bitmap, sharp: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val wash = remember(scheme, sharp) { Brush.verticalGradient(scheme.wallpaperWash(sharp)) }
    Box(modifier.fillMaxSize()) {
        Image(
            bitmap = remember(bitmap) { bitmap.asImageBitmap() },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        Box(Modifier.matchParentSize().background(wash))
    }
}
