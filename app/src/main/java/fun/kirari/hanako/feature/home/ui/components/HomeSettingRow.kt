package `fun`.kirari.hanako.feature.home.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal val HomeCardInset = 16.dp
private val ActionWidth = 52.dp

/** The text owns both vertical insets. A trailing control never adds another layer of padding. */
@Composable
internal fun HomeSettingRow(
    title: String,
    description: String? = null,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = HomeCardInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(vertical = HomeCardInset),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box(Modifier.widthIn(min = ActionWidth), contentAlignment = Alignment.Center) { action() }
    }
}

@Composable
internal fun HomeTextAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(
        modifier = Modifier.widthIn(min = ActionWidth),
        enabled = enabled,
        onClick = onClick,
        contentPadding = PaddingValues(0.dp)
    ) { Text(text) }
}

@Composable
internal fun HomeRowDivider() {
    HorizontalDivider(Modifier.padding(horizontal = HomeCardInset), color = MaterialTheme.colorScheme.outlineVariant)
}
