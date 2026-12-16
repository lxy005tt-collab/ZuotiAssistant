package `fun`.kirari.hanako.app

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import `fun`.kirari.hanako.app.navigation.HanakoApp
import `fun`.kirari.hanako.app.navigation.AppViewModel
import `fun`.kirari.hanako.core.ui.theme.HanakoTheme

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<AppViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("HanakoAI", "Uncaught exception in thread ${thread.name}", throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }
        setContent {
            HanakoTheme {
                val store = HanakoApplication.instance.container.settingsStore
                val scope = rememberCoroutineScope()
                val recovery = remember { mutableStateOf<String?>(null) }
                if (store.readError.collectAsState().value) {
                    AlertDialog(
                        onDismissRequest = {},
                        title = { Text("设置和历史暂时无法读取") },
                        text = { Text(recovery.value ?: "已暂停写入。可尝试修复不兼容的选项，未知选项将恢复默认值。原始数据会保存在应用私有目录。") },
                        confirmButton = {
                            TextButton(enabled = recovery.value != "正在恢复…", onClick = {
                                recovery.value = "正在恢复…"
                                scope.launch {
                                    if (!runCatching { store.recover() }.getOrDefault(false)) {
                                        recovery.value = "未能恢复，原数据未改动。请检查存储空间或使用兼容版本。"
                                    }
                                }
                            }) { Text("尝试恢复") }
                        },
                        dismissButton = { TextButton(onClick = { finish() }) { Text("退出") } }
                    )
                } else {
                    HanakoApp(viewModel)
                }
            }
        }
    }

}
