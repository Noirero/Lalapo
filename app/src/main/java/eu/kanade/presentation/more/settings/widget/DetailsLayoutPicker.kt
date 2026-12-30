package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.ThemeKeys
import eu.kanade.domain.ui.UiPreferences
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Composable
internal fun DetailsLayoutPicker(preferences: UiPreferences) {
    val layout by preferences.detailsLayout.collectAsState()
    val colors = MaterialTheme.colorScheme
    Column(Modifier.selectableGroup().padding(horizontal = PrefsHorizontalPadding)) {
        for ((id, label) in listOf(
            ThemeKeys.COMPACT to AMMR.strings.details_compact,
            ThemeKeys.EXPRESSIVE to AMMR.strings.details_expressive,
            ThemeKeys.PREVIOUS to AMMR.strings.details_previous,
        )) {
            val selected = layout == id
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .selectable(selected, role = Role.RadioButton) { preferences.detailsLayout.set(id) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(selected, onClick = null)
                Text(stringResource(label), Modifier.weight(1f))
                if (id != ThemeKeys.PREVIOUS) {
                    val compact = id == ThemeKeys.COMPACT
                    Box(Modifier.size(80.dp, 52.dp).background(colors.surfaceContainer, MaterialTheme.shapes.small)) {
                        Box(
                            Modifier.align(if (compact) Alignment.CenterStart else Alignment.TopCenter)
                                .padding(4.dp).size(if (compact) 18.dp else 22.dp, 28.dp)
                                .background(colors.primary, MaterialTheme.shapes.extraSmall),
                        )
                        Column(
                            Modifier.align(if (compact) Alignment.CenterEnd else Alignment.BottomCenter).padding(5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Box(Modifier.size(42.dp, 4.dp).background(colors.onSurface))
                            Box(Modifier.size(30.dp, 3.dp).background(colors.onSurfaceVariant))
                        }
                    }
                }
            }
        }
    }
}
