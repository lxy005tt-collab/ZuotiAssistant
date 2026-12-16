package `fun`.kirari.hanako.feature.settings.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Adjust
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import `fun`.kirari.hanako.core.data.FloatingWindowSettings
import `fun`.kirari.hanako.feature.home.presentation.RegisterScrollToTopHandler
import kotlinx.coroutines.launch

@Composable
fun MoreSettingsScreen(
    scrollRoute: String,
    floatingWindowSettings: FloatingWindowSettings,
    onOpenOverlayPermission: () -> Unit,
    completionNotifications: Boolean,
    onCompletionNotifications: (Boolean) -> Unit,
    onUpdateFloatingWindowSettings: (FloatingWindowSettings) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val allowed = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        allowed.value = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    val request = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        allowed.value = granted
        onCompletionNotifications(granted)
    }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    RegisterScrollToTopHandler(route = scrollRoute) {
        coroutineScope.launch { listState.animateScrollToItem(0) }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MoreSettingCard(Icons.Default.Adjust, "悬浮窗", "调整入口、答案气泡与显示方式。",
                trailing = {
                    OutlinedButton(onClick = { onUpdateFloatingWindowSettings(FloatingWindowSettings()) }) { Text("重置") }
                }) {
                FloatingWindowSettingsCard(floatingWindowSettings, onUpdateFloatingWindowSettings)
                OutlinedButton(onClick = onOpenOverlayPermission, modifier = Modifier.fillMaxWidth()) {
                    Text("权限设置")
                }
            }
        }
        item {
            SwitchSettingRow(
                title = "自动处理完成通知",
                subtitle = if (allowed.value) "自动处理完成后发送系统通知" else "通知未授权，点击文字打开系统设置",
                checked = completionNotifications && allowed.value,
                onTextClick = {
                    val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:${context.packageName}"))
                    context.startActivity(intent)
                },
                onCheckedChange = { enabled ->
                    if (enabled && !allowed.value && android.os.Build.VERSION.SDK_INT >= 33) {
                        request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else if (enabled && !allowed.value) {
                        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:${context.packageName}")))
                    } else onCompletionNotifications(enabled)
                }
            )
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}
