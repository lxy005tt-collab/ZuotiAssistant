package `fun`.kirari.llm.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class SseStreamClient(
    private val client: OkHttpClient,
    private val logger: LlmLogger = NoopLlmLogger,
    private val idleTimeoutMillis: Long = 90_000L
) {
    private val tag = "KirariLlmSse"

    data class StreamEventResult(
        val delta: String? = null,
        val done: Boolean = false,
        val activity: Boolean = false
    )

    suspend fun stream(
        request: Request,
        firstDeltaTimeoutMillis: Long = 10_000L,
        onEvent: (eventSource: EventSource, type: String?, id: String?, data: String) -> StreamEventResult?,
        onDelta: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { cont ->
            val builder = StringBuilder()
            val finished = AtomicBoolean(false)
            val firstDeltaReceived = AtomicBoolean(false)
            var eventCount = 0
            val source = AtomicReference<EventSource?>()
            // A single pending progress signal is sufficient. Only the deadline is conflated,
            // never model text, tool arguments or terminal events.
            val progress = Channel<Unit>(Channel.CONFLATED)
            lateinit var watchdog: Job

            fun finish(block: () -> Unit) {
                if (finished.compareAndSet(false, true)) {
                    watchdog.cancel()
                    source.get()?.cancel()
                    block()
                }
            }

            watchdog = CoroutineScope(cont.context).launch(start = CoroutineStart.LAZY) {
                var limit = firstDeltaTimeoutMillis
                while (!finished.get()) {
                    if (withTimeoutOrNull(limit) { progress.receive() } == null) {
                        finish {
                            val message = if (firstDeltaReceived.get()) "模型响应中断，等待后续内容超时"
                                else "首字延迟超时（${limit / 1000} 秒）"
                            cont.resumeWithException(SocketTimeoutException(message))
                        }
                        return@launch
                    }
                    limit = idleTimeoutMillis
                }
            }
            cont.invokeOnCancellation {
                finished.set(true)
                watchdog.cancel()
                source.get()?.cancel()
            }
            val listener = object : EventSourceListener() {
                override fun onOpen(eventSource: EventSource, response: Response) {
                    logger.i(tag, "stream opened code=${response.code} url=${request.url}")
                }

                override fun onEvent(
                    eventSource: EventSource,
                    id: String?,
                    type: String?,
                    data: String
                ) {
                    try {
                        if (finished.get()) return
                        eventCount += 1
                        if (eventCount <= 5 || eventCount % 25 == 0) {
                            logger.d(tag, "stream event#$eventCount type=$type id=$id dataLength=${data.length}")
                        }
                        if (logger.isVerboseEnabled) {
                            logger.v(tag, "stream raw event#$eventCount type=$type id=$id data=${data.sanitizeForLog()}")
                        }
                        val result = onEvent(eventSource, type, id, data)
                        val delta = result?.delta
                        if (!delta.isNullOrEmpty() || result?.activity == true) {
                            firstDeltaReceived.set(true)
                            progress.trySend(Unit).getOrThrow()
                        }
                        if (!delta.isNullOrEmpty()) {
                            builder.append(delta)
                            onDelta(delta)
                        }
                        if (result?.done == true) {
                            logger.i(tag, "stream completed by protocol signal totalEvents=$eventCount outputLength=${builder.length} url=${request.url}")
                            finish { cont.resume(builder.toString()) }
                        }
                    } catch (t: Throwable) {
                        finish { cont.resumeWithException(t) }
                    }
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    if (finished.get()) {
                        response?.close()
                        return
                    }
                    logger.e(tag, "stream failure code=${response?.code} url=${request.url}", t)
                    response?.close()
                    val normalized = if (
                        !firstDeltaReceived.get() &&
                        (t is SocketTimeoutException || t?.message?.contains("timeout", ignoreCase = true) == true)
                    ) {
                        SocketTimeoutException("首字延迟超时（${firstDeltaTimeoutMillis / 1000} 秒）")
                    } else {
                        t
                    }
                    finish {
                        cont.resumeWithException(
                            normalized ?: IllegalStateException(
                                "Stream failed: ${response?.code ?: "unknown"}"
                            )
                        )
                    }
                }

                override fun onClosed(eventSource: EventSource) {
                    finish { cont.resumeWithException(java.io.IOException("连接提前关闭，未收到完整回答")) }
                }
            }

            val eventSource = EventSources.createFactory(client).newEventSource(request, listener)
            source.set(eventSource)
            if (finished.get()) eventSource.cancel() else watchdog.start()
        }
    }
}
