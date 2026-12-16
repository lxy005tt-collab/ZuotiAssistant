package `fun`.kirari.hanako.feature.overlay.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `fun`.kirari.hanako.core.data.AppSettings
import `fun`.kirari.hanako.feature.overlay.state.BubbleMenuItem
import `fun`.kirari.hanako.feature.overlay.window.BubbleMenuRegistry
import `fun`.kirari.hanako.feature.overlay.window.CompactPanelLayout

@Composable
internal fun CompactOverlaySettings(
    settings: AppSettings,
    layout: CompactPanelLayout,
    busy: Boolean = false,
    onSelect: (BubbleMenuItem) -> Unit
) {
    val entries = BubbleMenuRegistry.shortcuts(settings.floatingWindow)
    val density = LocalDensity.current
    // Keep both characters readable without moving the icons off the header axes.
    val labelSize = with(density) {
        val smallest = if (layout.columns <= 2) layout.outerCellWidth
            else minOf(layout.innerCellWidth, layout.outerCellWidth)
        minOf(11.sp.toPx(), smallest / 2.2f).toSp()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        entries.chunked(layout.columns).forEach { row ->
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = if (row.size == 1) Arrangement.Center else Arrangement.SpaceBetween) {
                row.forEachIndexed { index, entry ->
                    val edge = index == 0 || index == row.lastIndex
                    val width = if (edge) layout.outerCellWidth else layout.innerCellWidth
                    val enabled = entry.isEnabled(settings) && (!busy ||
                        (entry.item != BubbleMenuItem.SelectRegion && entry.item != BubbleMenuItem.NewConversation))
                    Column(
                        Modifier.width(with(density) { width.toDp() })
                            .height(with(density) { layout.rowHeight.toDp() })
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (entry.isChecked(settings)) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable(enabled = enabled, role = Role.Button) { onSelect(entry.item) }
                            .alpha(if (enabled) 1f else .38f)
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                    ) {
                        Icon(painterResource(entry.iconRes), null, Modifier.size(20.dp))
                        Text(entry.label, style = MaterialTheme.typography.labelSmall, fontSize = labelSize,
                            lineHeight = labelSize * 1.45f, letterSpacing = 0.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
