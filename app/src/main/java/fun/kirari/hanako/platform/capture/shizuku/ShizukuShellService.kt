package `fun`.kirari.hanako.platform.capture.shizuku

import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

class ShizukuShellService : IShizukuShellService.Stub() {
    override fun capture(): ParcelFileDescriptor {
        val (reader, writer) = ParcelFileDescriptor.createReliablePipe()
        try {
            Thread({ captureTo(writer) }, "hanako-capture-pipe").start()
            return reader
        } catch (failure: Throwable) {
            reader.close()
            writer.close()
            throw failure
        }
    }

    private fun captureTo(writer: ParcelFileDescriptor) {
        val process = try {
            ProcessBuilder("screencap", "-p").start()
        } catch (failure: Exception) {
            runCatching { writer.closeWithError("无法启动截图服务") }
            return
        }
        fun stop() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) process.destroyForcibly() else process.destroy()
        }
        val timeout = watchdog.schedule({
            runCatching { writer.closeWithError("Shizuku 截图超时") }
            stop()
        }, 15, TimeUnit.SECONDS)
        val output = ParcelFileDescriptor.AutoCloseOutputStream(writer)
        try {
            // Drain diagnostics separately so they can neither block nor corrupt the image stream.
            Thread({
                runCatching {
                    process.errorStream.use { errors ->
                        val buffer = ByteArray(1024)
                        while (errors.read(buffer) >= 0) Unit
                    }
                }
            }, "hanako-capture-errors").start()
            process.inputStream.use { copyCapture(it, output) }
            check(process.waitFor() == 0)
        } catch (error: Exception) {
            runCatching { writer.closeWithError("Shizuku 截图失败，请检查服务或重试") }
            stop()
        } finally {
            timeout.cancel(false)
            runCatching { output.close() }
            runCatching { process.outputStream.close() }
        }
    }

    private companion object {
        val watchdog = ScheduledThreadPoolExecutor(1).apply { removeOnCancelPolicy = true }
    }
}

internal fun copyCapture(input: InputStream, output: OutputStream, limit: Int = 48 * 1024 * 1024) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var remaining = limit
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        check(count <= remaining) { "截图过大" }
        output.write(buffer, 0, count)
        remaining -= count
    }
    check(remaining != limit) { "未收到截图数据" }
}

internal fun readCaptureBytes(input: InputStream): ByteArray {
    val output = ByteArrayOutputStream()
    copyCapture(input, output)
    return output.toByteArray()
}
