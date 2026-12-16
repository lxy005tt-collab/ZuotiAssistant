package `fun`.kirari.hanako.feature.home.ui.components

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import `fun`.kirari.hanako.platform.capture.shizuku.ShizukuAuthorizationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

private const val CAPTURE_PERMISSION_REQUEST = 2107

@Composable
internal fun ShizukuStatusCard() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var running by remember { mutableStateOf(false) }
    var authorized by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var refreshJob by remember { mutableStateOf<Job?>(null) }
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            // Binder calls may block, especially immediately after process start.
            val status = withContext(Dispatchers.IO) {
                val connected = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
                val permitted = connected && runCatching {
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                }.getOrDefault(false)
                connected to permitted
            }
            running = status.first
            authorized = status.second
            checked = true
            ShizukuAuthorizationManager.setAuthorized(authorized)
        }
    }
    DisposableEffect(lifecycleOwner) {
        val received = Shizuku.OnBinderReceivedListener { refresh() }
        val dead = Shizuku.OnBinderDeadListener { refresh() }
        val permission = Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
            if (requestCode == CAPTURE_PERMISSION_REQUEST) refresh()
        }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh() }
        Shizuku.addBinderReceivedListenerSticky(received)
        Shizuku.addBinderDeadListener(dead)
        Shizuku.addRequestPermissionResultListener(permission)
        lifecycleOwner.lifecycle.addObserver(observer)
        refresh()
        onDispose {
            refreshJob?.cancel()
            Shizuku.removeBinderReceivedListener(received)
            Shizuku.removeBinderDeadListener(dead)
            Shizuku.removeRequestPermissionResultListener(permission)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val description = when {
        !checked -> "正在检查连接"
        !running -> "未运行，请先启动服务"
        !authorized -> "已运行，等待授权"
        else -> "已连接 · 已授权"
    }
    HomeSettingRow("Shizuku 服务", description) {
        if (running && !authorized) {
            HomeTextAction("授权") {
                runCatching { Shizuku.requestPermission(CAPTURE_PERMISSION_REQUEST) }.onFailure {
                    Toast.makeText(context, "无法请求授权，请打开 Shizuku 检查状态", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            HomeTextAction(if (running) "管理" else "去启动", enabled = checked) {
                runCatching {
                    context.startActivity(Intent().setComponent(ComponentName(
                        "moe.shizuku.privileged.api", "moe.shizuku.manager.MainActivity")))
                }.onFailure {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/zh-hans/download/")))
                    }.onFailure {
                        Toast.makeText(context, "请先安装 Shizuku", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}
