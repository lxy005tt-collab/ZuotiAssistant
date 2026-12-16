package `fun`.kirari.hanako.feature.home.ui.components

import android.os.Build
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `fun`.kirari.hanako.feature.overlay.state.OverlayStealthStatus
import `fun`.kirari.hanako.feature.overlay.state.StealthStatus

@Composable
internal fun StealthModeRow(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val status by OverlayStealthStatus.status.collectAsStateWithLifecycle()
    val unsupported = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || status == StealthStatus.UNSUPPORTED
    val interactions = remember { MutableInteractionSource() }
    HomeSettingRow(
        title = "隐匿模式",
        description = if (enabled && unsupported) "当前设备不支持隐匿模式" else "在截图和录屏中隐藏悬浮窗",
        modifier = Modifier.toggleable(
            value = enabled,
            interactionSource = interactions,
            indication = null,
            role = Role.Switch,
            onValueChange = onToggle
        )
    ) {
        Switch(checked = enabled, onCheckedChange = null, interactionSource = interactions)
    }
}
