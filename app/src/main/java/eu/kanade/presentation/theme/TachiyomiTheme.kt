package eu.kanade.presentation.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.DesignStyle
import eu.kanade.domain.ui.model.ModernThemePreset
import eu.kanade.presentation.theme.colorscheme.BaseColorScheme
import eu.kanade.presentation.theme.colorscheme.CatppuccinColorScheme
import eu.kanade.presentation.theme.colorscheme.CloudflareColorScheme
import eu.kanade.presentation.theme.colorscheme.CottoncandyColorScheme
import eu.kanade.presentation.theme.colorscheme.DoomColorScheme
import eu.kanade.presentation.theme.colorscheme.GreenAppleColorScheme
import eu.kanade.presentation.theme.colorscheme.LavenderColorScheme
import eu.kanade.presentation.theme.colorscheme.MatrixColorScheme
import eu.kanade.presentation.theme.colorscheme.MidnightDuskColorScheme
import eu.kanade.presentation.theme.colorscheme.MochaColorScheme
import eu.kanade.presentation.theme.colorscheme.MonetColorScheme
import eu.kanade.presentation.theme.colorscheme.MonochromeColorScheme
import eu.kanade.presentation.theme.colorscheme.NordColorScheme
import eu.kanade.presentation.theme.colorscheme.SapphireColorScheme
import eu.kanade.presentation.theme.colorscheme.StrawberryColorScheme
import eu.kanade.presentation.theme.colorscheme.TachiyomiColorScheme
import eu.kanade.presentation.theme.colorscheme.TakoColorScheme
import eu.kanade.presentation.theme.colorscheme.TealTurqoiseColorScheme
import eu.kanade.presentation.theme.colorscheme.TidalWaveColorScheme
import eu.kanade.presentation.theme.colorscheme.TokyoNightColorScheme
import eu.kanade.presentation.theme.colorscheme.YinYangColorScheme
import eu.kanade.presentation.theme.colorscheme.YotsubaColorScheme
import eu.kanade.presentation.theme.palette.PalettePreset
import eu.kanade.presentation.theme.palette.PaletteSource
import mihon.app.di.appGraph
import tachiyomi.presentation.core.util.collectAsState

@Composable
fun TachiyomiTheme(
    appTheme: AppTheme? = null,
    amoled: Boolean? = null,
    designStyle: DesignStyle? = null,
    modernThemePreset: ModernThemePreset? = null,
    wallpaperEnabled: Boolean = true,
    privateSession: Boolean? = null,
    allowPersonalWallpaper: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val uiPreferences = remember { context.appGraph.uiPreferences }
    val style = designStyle ?: uiPreferences.designStyle.collectAsState().value
    // Explicit preview parameters are isolated from the active palette, including old Modern previews.
    val selection = if (designStyle == null && modernThemePreset == null && style == DesignStyle.MODERN) {
        val visual by uiPreferences.visualId.collectAsState()
        val source by uiPreferences.paletteId.collectAsState()
        val accent by uiPreferences.customAccent.collectAsState()
        PaletteSelection.read(style, visual, source, accent)
    } else {
        null
    }
    val sessionActive = if (selection != null) {
        privateSession ?: context.appGraph.basePreferences.incognitoMode.collectAsState().value
    } else {
        false
    }
    val revision = if (allowPersonalWallpaper && wallpaperEnabled && selection?.preset == PalettePreset.CUSTOM) {
        rememberWallpaperRevision(uiPreferences, sessionActive)
    } else {
        null
    }
    val active = if (revision != null && uiPreferences.wallpaperSync.collectAsState().value) {
        selection?.copy(image = revision.seeds, intensity = uiPreferences.wallpaperIntensity.collectAsState().value)
    } else {
        selection
    }
    BaseTachiyomiTheme(
        appTheme = appTheme ?: uiPreferences.appTheme.collectAsState().value,
        isAmoled = amoled ?: uiPreferences.themeDarkAmoled.collectAsState().value,
        designStyle = style,
        modernThemePreset = selection?.preset?.artworkPreset ?: modernThemePreset
            ?: uiPreferences.modernThemePreset.collectAsState().value,
        selection = active,
        privateSession = sessionActive,
        wallpaper = revision,
        wallpaperEnabled = wallpaperEnabled,
        content = content,
    )
}

@Composable
fun TachiyomiPreviewTheme(
    appTheme: AppTheme = AppTheme.DEFAULT,
    isAmoled: Boolean = false,
    designStyle: DesignStyle = DesignStyle.CLASSIC,
    modernThemePreset: ModernThemePreset = ModernThemePreset.LALAPO,
    content: @Composable () -> Unit,
) = BaseTachiyomiTheme(appTheme, isAmoled, designStyle, modernThemePreset, wallpaperEnabled = false, content = content)

@Composable
internal fun BaseTachiyomiTheme(
    appTheme: AppTheme,
    isAmoled: Boolean,
    designStyle: DesignStyle,
    modernThemePreset: ModernThemePreset,
    wallpaperEnabled: Boolean,
    selection: PaletteSelection? = null,
    privateSession: Boolean = false,
    wallpaper: WallpaperRevision? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val resolved = remember(context, selection, isDark, isAmoled) {
        val dynamic = if (selection?.source == PaletteSource.EXPRESSIVE) context.expressiveColors(isDark) else null
        selection?.resolve(isDark, isAmoled, dynamic)
    }
    val customColors = if (selection == null && designStyle == DesignStyle.MODERN &&
        modernThemePreset == ModernThemePreset.CUSTOM
    ) {
        val preferences = remember(context) { context.appGraph.uiPreferences }
        val primary by preferences.modernCustomPrimary.collectAsState()
        val secondary by preferences.modernCustomSecondaryOverride.collectAsState()
        val tertiary by preferences.modernCustomTertiaryOverride.collectAsState()
        remember(primary, secondary, tertiary) {
            ModernCustomColors.fromStored(primary, secondary, tertiary)
        }
    } else {
        null
    }
    val colorScheme =
        resolved?.scheme
            ?: remember(context, appTheme, isDark, isAmoled, designStyle, modernThemePreset, customColors) {
                resolveDesignStyleColorScheme(
                    designStyle = designStyle,
                    modernThemePreset = modernThemePreset,
                    isDark = isDark,
                    isAmoled = isAmoled,
                    customColors = customColors,
                    classicResolver = {
                        getThemeColorScheme(
                            context = context,
                            appTheme = appTheme,
                            isDark = isDark,
                            isAmoled = isAmoled,
                        )
                    },
                )
            }
    val modernDefinition = remember(designStyle, modernThemePreset, customColors, selection) {
        if (selection != null) {
            ModernThemeDefinitions.find(modernThemePreset)
        } else if (designStyle == DesignStyle.MODERN) {
            if (modernThemePreset == ModernThemePreset.CUSTOM) {
                ModernThemeDefinitions.custom(requireNotNull(customColors))
            } else {
                requireNotNull(ModernThemeDefinitions.find(modernThemePreset)) {
                    "Modern preset $modernThemePreset has no authored production definition"
                }
            }
        } else {
            null
        }
    }
    val modernVisualPalette = remember(colorScheme, modernDefinition, isDark, isAmoled, resolved) {
        resolved?.effects?.asVisualPalette(colorScheme) ?: resolveModernVisualPalette(
            colorScheme = colorScheme,
            enabled = modernDefinition != null,
            definition = modernDefinition,
            isAmoled = isDark && isAmoled,
        )
    }

    val sessionPalette = modernVisualPalette.forSession(privateSession)
    val personal = sessionPalette.visiblePersonalWallpaper(
        wallpaper?.takeIf { wallpaperEnabled && selection?.preset == PalettePreset.CUSTOM },
    )
    val showWallpaper = wallpaperEnabled && !sessionPalette.wallpaperHidden &&
        (personal != null || (modernDefinition != null && modernDefinition.preset != ModernThemePreset.CUSTOM))
    val presentationColorScheme =
        remember(colorScheme, showWallpaper, isDark, isAmoled, modernVisualPalette) {
            val components = modernVisualPalette.componentScheme
            if (components != null) {
                // Only the page backdrop exposes artwork. Dialogs, menus and sheets keep opaque fills.
                if (showWallpaper) {
                    components.copy(background = components.pageBackdrop())
                } else {
                    components
                }
            } else {
                resolveModernPresentationColorScheme(
                    colorScheme = colorScheme,
                    wallpaperEnabled = showWallpaper,
                    isDark = isDark,
                    isAmoled = isDark && isAmoled,
                )
            }
        }

    // Keep the navigator and onboarding step alive when switching into or out of a wallpaper.
    val latestContent by rememberUpdatedState(content)
    val themedContent = remember { movableContentOf { latestContent() } }
    CompositionLocalProvider(
        LocalPersonalWallpaper provides personal,
        LocalWallpaperSelection provides selection?.takeIf { personal != null },
        LocalModernVisualPalette provides sessionPalette,
        LocalModernArtworkIdentity provides (
            modernDefinition?.artworkIdentity
                ?: ModernArtworkIdentity.CUSTOM_WAVES.takeIf { selection != null }
            ),
    ) {
        MaterialExpressiveTheme(colorScheme = presentationColorScheme) {
            if (showWallpaper) {
                Box(modifier = Modifier.fillMaxSize()) {
                    ModernGlobalBackground(modifier = Modifier.fillMaxSize())
                    themedContent()
                }
            } else {
                themedContent()
            }
        }
    }
}

internal fun resolveModernPresentationColorScheme(
    colorScheme: ColorScheme,
    wallpaperEnabled: Boolean,
    isDark: Boolean,
    isAmoled: Boolean,
): ColorScheme {
    if (!wallpaperEnabled) return colorScheme

    val backgroundAlpha = when {
        isAmoled -> 0.82f
        isDark -> 0.52f
        else -> 0.44f
    }
    return colorScheme.copy(
        background = colorScheme.background.copy(alpha = backgroundAlpha),
        surface = colorScheme.surface.copy(alpha = if (isAmoled) 0.86f else backgroundAlpha),
        surfaceContainerLowest = colorScheme.surfaceContainerLowest.copy(
            alpha = when {
                isAmoled -> 0.92f
                isDark -> 0.64f
                else -> 0.58f
            },
        ),
        surfaceContainerLow = colorScheme.surfaceContainerLow.copy(
            alpha = when {
                isAmoled -> 0.94f
                isDark -> 0.70f
                else -> 0.64f
            },
        ),
        surfaceContainer = colorScheme.surfaceContainer.copy(
            alpha = when {
                isAmoled -> 0.96f
                isDark -> 0.76f
                else -> 0.70f
            },
        ),
        surfaceContainerHigh = colorScheme.surfaceContainerHigh.copy(
            alpha = when {
                isAmoled -> 0.97f
                isDark -> 0.82f
                else -> 0.76f
            },
        ),
        surfaceContainerHighest = colorScheme.surfaceContainerHighest.copy(
            alpha = when {
                isAmoled -> 0.98f
                isDark -> 0.88f
                else -> 0.82f
            },
        ),
    )
}

private fun getThemeColorScheme(
    context: Context,
    appTheme: AppTheme,
    isDark: Boolean,
    isAmoled: Boolean,
): ColorScheme {
    val colorScheme = if (appTheme == AppTheme.MONET) {
        MonetColorScheme(context)
    } else {
        colorSchemes.getOrDefault(appTheme, TachiyomiColorScheme)
    }
    return colorScheme.getColorScheme(
        isDark = isDark,
        isAmoled = isAmoled,
        overrideDarkSurfaceContainers = appTheme != AppTheme.MONET,
    )
}

// AY -->
private const val RIPPLE_DRAGGED_ALPHA = .1f
private const val RIPPLE_FOCUSED_ALPHA = .1f
private const val RIPPLE_HOVERED_ALPHA = .1f
private const val RIPPLE_PRESSED_ALPHA = .1f

val playerRippleConfiguration
    @Composable get() = RippleConfiguration(
        color = if (isSystemInDarkTheme()) Color.White else Color.Black,
        rippleAlpha = RippleAlpha(
            draggedAlpha = RIPPLE_DRAGGED_ALPHA,
            focusedAlpha = RIPPLE_FOCUSED_ALPHA,
            hoveredAlpha = RIPPLE_HOVERED_ALPHA,
            pressedAlpha = RIPPLE_PRESSED_ALPHA,
        ),
    )
// <-- AY

private val colorSchemes: Map<AppTheme, BaseColorScheme> = mapOf(
    AppTheme.DEFAULT to TachiyomiColorScheme,
    AppTheme.CATPPUCCIN to CatppuccinColorScheme,
    AppTheme.TOKYONIGHT to TokyoNightColorScheme,
    // AY -->
    AppTheme.CLOUDFLARE to CloudflareColorScheme,
    AppTheme.COTTONCANDY to CottoncandyColorScheme,
    AppTheme.DOOM to DoomColorScheme,
    // <-- AY
    AppTheme.GREEN_APPLE to GreenAppleColorScheme,
    AppTheme.LAVENDER to LavenderColorScheme,
    // AY -->
    AppTheme.MATRIX to MatrixColorScheme,
    // <-- AY
    AppTheme.MIDNIGHT_DUSK to MidnightDuskColorScheme,
    // AY -->
    AppTheme.MOCHA to MochaColorScheme,
    // <-- AY
    AppTheme.MONOCHROME to MonochromeColorScheme,
    AppTheme.NORD to NordColorScheme,
    // AY -->
    AppTheme.SAPPHIRE to SapphireColorScheme,
    // <-- AY
    AppTheme.STRAWBERRY_DAIQUIRI to StrawberryColorScheme,
    AppTheme.TAKO to TakoColorScheme,
    AppTheme.TEALTURQUOISE to TealTurqoiseColorScheme,
    AppTheme.TIDAL_WAVE to TidalWaveColorScheme,
    AppTheme.YINYANG to YinYangColorScheme,
    AppTheme.YOTSUBA to YotsubaColorScheme,
)
