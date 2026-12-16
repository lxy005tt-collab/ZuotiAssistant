package `fun`.kirari.hanako.platform.capture.shizuku

import java.io.ByteArrayOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class CapturePipeTest {
    @Test fun largeFrameCrossesASmallPipeAndRejectsExcessData() {
        val frame = ByteArray(2 * 1024 * 1024 + 31) { it.toByte() }
        val input = PipedInputStream(8192)
        val output = PipedOutputStream(input)
        val producer = CompletableFuture.runAsync { output.use { copyCapture(frame.inputStream(), it) } }
        assertArrayEquals(frame, input.use(::readCaptureBytes))
        producer.get(5, TimeUnit.SECONDS)
        val limited = ByteArrayOutputStream()
        assertThrows(IllegalStateException::class.java) { copyCapture(frame.inputStream(), limited, 8192) }
        assertTrue(limited.size() <= 8192)
        assertThrows(IllegalStateException::class.java) { readCaptureBytes(ByteArray(0).inputStream()) }
    }
}
