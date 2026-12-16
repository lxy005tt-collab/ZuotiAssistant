package `fun`.kirari.hanako.feature.home.ui.components

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import `fun`.kirari.hanako.core.data.ScreenCaptureMethod

@Composable
internal fun CaptureMethodSelector(
    selectedMethod: ScreenCaptureMethod,
    overlayEnabled: Boolean,
    onSelect: (ScreenCaptureMethod) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val systemCapture = selectedMethod == ScreenCaptureMethod.MEDIA_PROJECTION
    val description = when {
        overlayEnabled -> "切换方案后需重新启动悬浮窗。"
        systemCapture -> "由系统提供屏幕截图"
        else -> "通过 Shizuku 按需截图"
    }
    HomeSettingRow("截图方案", description) {
        HomeTextAction(if (systemCapture) "系统录屏 ▾" else "Shizuku ▾") { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("系统录屏") }, onClick = {
                expanded = false
                onSelect(ScreenCaptureMethod.MEDIA_PROJECTION)
            })
            DropdownMenuItem(text = { Text("Shizuku") }, onClick = {
                expanded = false
                onSelect(ScreenCaptureMethod.SHIZUKU_ADB)
            })
        }
    }
}
