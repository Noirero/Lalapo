package eu.kanade.presentation.more.settings.widget

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.theme.LocalModernVisualPalette
import eu.kanade.presentation.theme.WallpaperImages
import eu.kanade.presentation.theme.WallpaperStore
import eu.kanade.presentation.theme.palette.Intensity
import eu.kanade.presentation.theme.palette.PaletteSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Composable
internal fun WallpaperEditor(preferences: UiPreferences, source: PaletteSource) {
    val context = LocalContext.current
    val store = remember(context) { WallpaperStore.get(context) }
    val state by store.state.collectAsState()
    val expected by preferences.wallpaperExpected.collectAsState()
    val sync by preferences.wallpaperSync.collectAsState()
    val intensity by preferences.wallpaperIntensity.collectAsState()
    val scope = rememberCoroutineScope()
    val hidden = LocalModernVisualPalette.current.wallpaperHidden
    var pending by remember(hidden) { mutableStateOf<WallpaperImages?>(null) }
    var deleting by remember(hidden) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun runImport(action: suspend () -> Unit) {
        if (busy || hidden) return
        busy = true
        failed = false
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                busy = false
            }
        }
    }

    val picked: (Uri?) -> Unit = { uri ->
        if (uri != null) runImport { pending = store.prepare(context, uri) }
    }
    val documents = rememberLauncherForActivityResult(OpenDocument(), picked)
    val photos = rememberLauncherForActivityResult(PickVisualMedia(), picked)
    fun openDocuments() {
        try {
            documents.launch(arrayOf("image/*"))
        } catch (_: ActivityNotFoundException) {
            failed = true
        }
    }
    val images = state.revision?.images
    Column(
        Modifier.padding(horizontal = PrefsHorizontalPadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(AMMR.strings.wallpaper_title), style = MaterialTheme.typography.titleMedium)
        if (hidden) {
            Text(stringResource(AMMR.strings.wallpaper_private))
            return@Column
        }
        Text(stringResource(AMMR.strings.wallpaper_local), style = MaterialTheme.typography.bodyMedium)
        if (state.needsRecovery(expected)) {
            Text(stringResource(AMMR.strings.wallpaper_reselect), color = MaterialTheme.colorScheme.error)
        }
        if (failed) Text(stringResource(AMMR.strings.wallpaper_error), color = MaterialTheme.colorScheme.error)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        TextButton(
            modifier = Modifier.heightIn(min = 48.dp),
            enabled = !busy && state.loaded,
            onClick = {
                try {
                    if (PickVisualMedia.isPhotoPickerAvailable(context)) {
                        photos.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                    } else {
                        openDocuments()
                    }
                } catch (_: ActivityNotFoundException) {
                    openDocuments()
                }
            },
        ) {
            Text(stringResource(if (images == null) AMMR.strings.wallpaper_pick else AMMR.strings.wallpaper_replace))
        }
        if (images != null || state.needsRecovery(expected)) {
            TextButton(onClick = { deleting = true }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(AMMR.strings.wallpaper_remove))
            }
        }
        if (images != null) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(sync, role = Role.Switch) { preferences.wallpaperSync.set(it) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(AMMR.strings.wallpaper_colors), Modifier.weight(1f))
                Switch(checked = sync, onCheckedChange = null)
            }
            if (sync && source != PaletteSource.MATCH_THEME) {
                Text(stringResource(AMMR.strings.wallpaper_priority))
            }
            if (sync) {
                Column(Modifier.selectableGroup()) {
                    Intensity.entries.forEach { option ->
                        val selected = option == intensity
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(selected, role = Role.RadioButton) {
                                    preferences.wallpaperIntensity.set(option)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected, onClick = null)
                            val label = when (option) {
                                Intensity.SOFT -> AMMR.strings.wallpaper_soft
                                Intensity.BALANCED -> AMMR.strings.wallpaper_balanced
                                Intensity.VIVID -> AMMR.strings.wallpaper_vivid
                            }
                            Text(stringResource(label))
                        }
                    }
                }
            }
        }
    }

    val candidate = pending
    if (!hidden && (candidate != null || deleting)) {
        val close = {
            pending = null
            deleting = false
        }
        AlertDialog(
            onDismissRequest = close,
            title = {
                Text(stringResource(if (deleting) AMMR.strings.wallpaper_remove else AMMR.strings.wallpaper_preview))
            },
            text = {
                if (candidate != null) {
                    Image(candidate.preview.asImageBitmap(), null, Modifier.fillMaxWidth().height(300.dp))
                } else {
                    Text(stringResource(AMMR.strings.wallpaper_confirm_remove))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    close()
                    runImport {
                        // A confirmed write can finish after this screen leaves composition.
                        withContext(NonCancellable) {
                            if (candidate != null) store.apply(candidate) else store.clear()
                            preferences.wallpaperExpected.set(candidate != null)
                        }
                    }
                }) {
                    Text(stringResource(if (deleting) AMMR.strings.wallpaper_remove else MR.strings.action_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = close) { Text(stringResource(MR.strings.action_cancel)) }
            },
        )
    }
}
