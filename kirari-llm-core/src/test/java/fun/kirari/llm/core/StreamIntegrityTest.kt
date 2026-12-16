package `fun`.kirari.llm.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class StreamIntegrityTest {
    private val chunk = """data: {"choices":[{"delta":{"content":"a"}}]}""" + "\n\n"
    private val end = "data: [DONE]\n\n"

    @Test
    fun slowCollectorGetsEveryDeltaBeforeToolCallAndCompletion() = runBlocking {
        MockWebServer().use { server ->
            val tool = """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"1","function":{"name":"test","arguments":"{}"}}]}}]}""" + "\n\n"
            val events = mutableListOf<LlmEvent>()
            server.enqueue(response(chunk.repeat(500) + tool + end))
            LlmClient().stream(server.request()).collect {
                events += it
                delay(2)
            }
            assertEquals(502, events.size)
            assertTrue(events.take(500).all { it is LlmEvent.TextDelta && it.text == "a" })
            assertTrue(events[500] is LlmEvent.ToolCall)
            assertEquals(LlmEvent.Done, events.last())
        }
    }

    @Test
    fun explicitFailureAndPrematureEofKeepPartialTextWithoutDone() = runBlocking {
        MockWebServer().use { server ->
            suspend fun checkFailure(body: String, kind: ProviderKind, expected: String) {
                server.enqueue(response(body))
                val events = mutableListOf<LlmEvent>()
                val failure = runCatching {
                    LlmClient().stream(server.request(kind)).collect { events.add(it) }
                }.exceptionOrNull()
                assertTrue(failure is IOException)
                assertTrue(events.none { it == LlmEvent.Done })
                assertEquals(expected, events.filterIsInstance<LlmEvent.TextDelta>().joinToString("") { it.text })
            }
            val chat = ProviderKind.OPENAI_COMPATIBLE
            checkFailure(chunk.repeat(2), chat, "aa")
            checkFailure(chunk + """data: {"error":{"message":"fail"}}""" + "\n\n" + end, chat, "a")
            checkFailure(chunk + """data: {"choices":[{"finish_reason":"length"}]}""" + "\n\n", chat, "a")
            val delta = """data: {"type":"response.output_text.delta","delta":"partial"}""" + "\n\n"
            for (status in listOf("failed", "incomplete")) {
                val failure = """data: {"type":"response.$status","response":{"status":"$status"}}""" + "\n\n"
                checkFailure(delta + failure + end, ProviderKind.OPENAI_RESPONSES, "partial")
            }
            server.enqueue(response(delta + """data: {"type":"response.completed"}""" + "\n\n"))
            var done = false
            LlmClient().stream(server.request(ProviderKind.OPENAI_RESPONSES)).collect {
                if (it == LlmEvent.Done) done = true
            }
            assertTrue(done)
        }
    }

    @Test
    fun idleDeadlineAppliesAfterTextOrToolProgress() = runBlocking {
        MockWebServer().use { server ->
            val client = SseStreamClient(OkHttpClient(), idleTimeoutMillis = 100L)
            for (tool in listOf(false, true)) {
                server.enqueue(response(chunk + end).throttleBody(chunk.length.toLong(), 450, TimeUnit.MILLISECONDS))
                var progressed = false
                val failure = runCatching {
                    client.stream(Request.Builder().url(server.url("/")).build(), firstDeltaTimeoutMillis = 2000L,
                        onEvent = { _, _, _, data ->
                            progressed = true
                            SseStreamClient.StreamEventResult(delta = if (tool) null else "a", activity = tool, done = data == "[DONE]")
                        }, onDelta = {})
                }.exceptionOrNull()
                assertTrue(progressed)
                assertTrue("Expected idle timeout, got $failure", failure is SocketTimeoutException)
            }
        }
    }

    private fun response(body: String) =
        MockResponse().setHeader("Content-Type", "text/event-stream").setBody(body)

    private fun MockWebServer.request(kind: ProviderKind = ProviderKind.OPENAI_COMPATIBLE) =
        StreamRequest(ProviderConfig(kind, url("/v1").toString()), "test", userPrompt = "sample",
            firstDeltaTimeoutMillis = 3000L, allowUserCertificates = false)
}
