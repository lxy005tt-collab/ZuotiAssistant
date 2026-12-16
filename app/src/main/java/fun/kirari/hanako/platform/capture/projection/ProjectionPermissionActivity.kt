package `fun`.kirari.hanako.platform.capture.projection

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import `fun`.kirari.hanako.platform.capture.CaptureLaunchContract
import `fun`.kirari.hanako.platform.capture.CaptureLaunchMode

class ProjectionPermissionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val launchMode = remember {
                intent.getStringExtra(CaptureLaunchContract.EXTRA_LAUNCH_MODE)
                    ?.let { runCatching { CaptureLaunchMode.valueOf(it) }.getOrNull() }
                    ?: CaptureLaunchMode.NORMAL
            }
            val projectionManager = remember {
                getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            }
            var launched by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            val launcher = rememberLauncherForActivityResult(StartActivityForResult()) { result ->
                if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                    val service = Intent(this, MediaProjectionForegroundService::class.java).apply {
                        action = MediaProjectionForegroundService.ACTION_START_SESSION
                        putExtra(MediaProjectionForegroundService.EXTRA_RESULT_CODE, result.resultCode)
                        putExtra(MediaProjectionForegroundService.EXTRA_RESULT_DATA, result.data)
                        putExtra(CaptureLaunchContract.EXTRA_LAUNCH_MODE, launchMode.name)
                    }
                    try {
                        ContextCompat.startForegroundService(this, service)
                        setResult(Activity.RESULT_OK)
                    } catch (error: RuntimeException) {
                        android.widget.Toast.makeText(this, "无法启动屏幕捕捉，请重新授权", android.widget.Toast.LENGTH_LONG).show()
                        setResult(Activity.RESULT_CANCELED)
                    }
                } else {
                    setResult(Activity.RESULT_CANCELED)
                }
                finish()
            }

            LaunchedEffect(Unit) {
                if (!launched) {
                    launched = true
                    launcher.launch(projectionManager.createScreenCaptureIntent())
                }
            }
        }
    }

}
