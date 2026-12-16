package `fun`.kirari.hanako.platform.capture.projection

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import `fun`.kirari.hanako.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import `fun`.kirari.hanako.platform.capture.CaptureLaunchContract
import `fun`.kirari.hanako.platform.capture.CaptureLaunchMode

class MediaProjectionForegroundService : Service() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.getIntExtra(EXTRA_RESULT_CODE, 0)
        val data = intent?.getParcelableExtraCompat<Intent>(EXTRA_RESULT_DATA)
        if (intent?.action != ACTION_START_SESSION || code != android.app.Activity.RESULT_OK || data == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        try {
            createNotificationChannel()
            startForeground(NOTIFICATION_ID, buildNotification())
            ProjectionSessionManager.startSession(this, code, data) { stopSelf(startId) }
            val mode = CaptureLaunchMode.entries.firstOrNull {
                it.name == intent.getStringExtra(CaptureLaunchContract.EXTRA_LAUNCH_MODE)
            } ?: CaptureLaunchMode.NORMAL
            startService(CaptureLaunchContract.overlayServiceIntent(this, mode))
        } catch (error: RuntimeException) {
            ProjectionSessionManager.stop()
            stopSelf(startId)
            android.widget.Toast.makeText(this, "无法创建屏幕捕捉会话，请重新授权", android.widget.Toast.LENGTH_LONG).show()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ProjectionSessionManager.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent().setClassName(packageName, "fun.kirari.hanako.app.MainActivity"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.capture_notification_title))
            .setContentText(getString(R.string.capture_notification_text))
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Hanako Capture",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_STOP = "fun.kirari.hanako.capture.STOP"
        const val ACTION_START_SESSION = "fun.kirari.hanako.capture.START_SESSION"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val CHANNEL_ID = "capture_service"
        private const val NOTIFICATION_ID = 2001
    }
}

object ProjectionSessionManager {
    private val _sessionActive = MutableStateFlow(false)
    val sessionActive: StateFlow<Boolean> = _sessionActive
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var callback: MediaProjection.Callback? = null
    private var unregisterDisplay: (() -> Unit)? = null

    @Synchronized
    fun startSession(context: Context, resultCode: Int, data: Intent, onEnded: () -> Unit) {
        stop()
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        val active = manager.getMediaProjection(resultCode, data) ?: error("无法创建屏幕捕捉会话")
        projection = active
        val handler = Handler(Looper.getMainLooper())
        val wm = context.getSystemService(WindowManager::class.java)
        @Suppress("DEPRECATION")
        fun metrics() = DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }
        val initial = metrics()

        fun end() {
            if (projection !== active) return
            stop()
            onEnded()
        }

        fun resize(width: Int, height: Int, density: Int) {
            if (projection !== active || width <= 0 || height <= 0) return
            try {
                resizeReader(width, height, density)
            } catch (error: RuntimeException) {
                end()
            }
        }

        val listener = object : MediaProjection.Callback() {
            override fun onStop() = end()

            override fun onCapturedContentResize(width: Int, height: Int) {
                resize(width, height, context.resources.displayMetrics.densityDpi)
            }
        }
        callback = listener
        active.registerCallback(listener, handler)
        val target = ImageReader.newInstance(initial.widthPixels, initial.heightPixels, PixelFormat.RGBA_8888, 3)
        reader = target
        display = checkNotNull(active.createVirtualDisplay(
            "hanako-live-capture", target.width, target.height, initial.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, target.surface, null, null
        ))
        if (Build.VERSION.SDK_INT < 34) {
            val displays = context.getSystemService(DisplayManager::class.java)
            val changes = object : DisplayManager.DisplayListener {
                override fun onDisplayChanged(displayId: Int) {
                    if (displayId != android.view.Display.DEFAULT_DISPLAY) return
                    val now = metrics()
                    resize(now.widthPixels, now.heightPixels, now.densityDpi)
                }
                override fun onDisplayAdded(displayId: Int) = Unit
                override fun onDisplayRemoved(displayId: Int) = Unit
            }
            displays.registerDisplayListener(changes, handler)
            unregisterDisplay = { displays.unregisterDisplayListener(changes) }
        }
        _sessionActive.value = true
    }

    @Synchronized
    private fun resizeReader(width: Int, height: Int, density: Int) {
        val previous = reader ?: return
        if (previous.width == width && previous.height == height) return
        val output = display ?: return
        val replacement = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        try {
            output.resize(width, height, density)
            output.surface = replacement.surface
            reader = replacement
        } finally {
            if (reader === replacement) previous.close() else replacement.close()
        }
    }

    fun hasActiveSession(): Boolean = _sessionActive.value

    @Synchronized
    fun discardPendingFrames() {
        reader?.acquireLatestImage()?.close()
    }

    suspend fun captureLatestBitmap(): Bitmap {
        repeat(15) {
            readFrame()?.let { return it }
            kotlinx.coroutines.delay(40L)
        }
        error("未获取到屏幕内容")
    }

    // Release/resize cannot invalidate a plane mid-copy. Never hold the lock waiting for a frame.
    @Synchronized
    private fun readFrame(): Bitmap? {
        val current = reader ?: error("屏幕捕捉会话未初始化")
        val image = current.acquireLatestImage() ?: return null
        image.use {
            val plane = it.planes.first()
            val width = it.width
            val height = it.height
            val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, height, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(plane.buffer)
            if (padded.width == width) return padded
            return try {
                Bitmap.createBitmap(padded, 0, 0, width, height)
            } finally {
                padded.recycle()
            }
        }
    }

    @Synchronized
    fun stop() {
        _sessionActive.value = false
        runCatching { unregisterDisplay?.invoke() }
        unregisterDisplay = null
        runCatching { display?.release() }
        display = null
        runCatching { reader?.close() }
        reader = null
        val active = projection
        projection = null
        callback?.let { runCatching { active?.unregisterCallback(it) } }
        callback = null
        runCatching { active?.stop() }
    }
}

private inline fun <reified T> Intent.getParcelableExtraCompat(name: String): T? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(name, T::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(name)
    }
}
