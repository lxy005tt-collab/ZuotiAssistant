package `fun`.kirari.hanako.feature.home.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import `fun`.kirari.hanako.core.data.ScreenCaptureMethod
import `fun`.kirari.hanako.core.model.ProcessingRoute
import `fun`.kirari.hanako.core.ui.components.SettingsGroup

/** Two compact groups, using the same surface and spacing as settings. */
@Composable
fun HeroSection(
    overlayEnabled: Boolean,
    hasOverlayPermission: Boolean,
    captureMethod: ScreenCaptureMethod,
    stealthEnabled: Boolean,
    onToggleStealth: (Boolean) -> Unit,
    staticModeEnabled: Boolean,
    route: ProcessingRoute,
    onSelectRoute: (ProcessingRoute) -> Unit,
    onSelectCaptureMethod: (ScreenCaptureMethod) -> Unit,
    onOpenOverlayPermission: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onStartAutoMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(HomeCardInset)) {
        SettingsGroup(padding = 0.dp) {
            ProcessingRouteMenu(route, onSelectRoute)
            HomeRowDivider()
            CaptureMethodSelector(captureMethod, overlayEnabled, onSelectCaptureMethod)
            HomeRowDivider()
            StealthModeRow(stealthEnabled, onToggleStealth)
            if (captureMethod == ScreenCaptureMethod.SHIZUKU_ADB) {
                HomeRowDivider()
                ShizukuStatusCard()
            }
        }
        val buttonShape = RoundedCornerShape(20.dp)
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(buttonShape)
                .combinedClickable(
                    onClick = {
                        when {
                            !hasOverlayPermission -> onOpenOverlayPermission()
                            overlayEnabled -> onToggleOverlay(false)
                            staticModeEnabled -> onStartAutoMode()
                            else -> onToggleOverlay(true)
                        }
                    },
                    onLongClick = {
                        if (!overlayEnabled && hasOverlayPermission && !staticModeEnabled) onStartAutoMode()
                    }
                ),
            shape = buttonShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            Box(Modifier.padding(14.dp), contentAlignment = Alignment.Center) {
                Text(when {
                    !hasOverlayPermission -> "允许悬浮窗"
                    overlayEnabled -> "关闭悬浮窗"
                    else -> "启动悬浮窗"
                }, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ProcessingRouteMenu(route: ProcessingRoute, onSelect: (ProcessingRoute) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val direct = route == ProcessingRoute.MULTIMODAL_DIRECT
    HomeSettingRow("解题方式", if (direct) "直接读取图片中的题目" else "先识字，再交给文本模型") {
        HomeTextAction(if (direct) "多模态 ▾" else "OCR ▾") { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("多模态 · 直接看图") }, onClick = {
                expanded = false
                onSelect(ProcessingRoute.MULTIMODAL_DIRECT)
            })
            DropdownMenuItem(text = { Text("OCR · 识字后解题") }, onClick = {
                expanded = false
                onSelect(ProcessingRoute.OCR_THEN_LLM)
            })
        }
    }
}
