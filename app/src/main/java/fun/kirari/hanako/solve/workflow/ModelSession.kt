package `fun`.kirari.hanako.solve.workflow

import `fun`.kirari.hanako.core.data.ModelProviderConfig
import `fun`.kirari.llm.core.LlmEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

// A null provider represents local OCR only. Answer endpoints always require a provider.
internal data class ModelTarget(val provider: ModelProviderConfig?, val model: String) {
    val remote get() = requireNotNull(provider)
    val label get() = if (provider == null) model else "$model（${provider.name}）"
}

/** Scoped to one answer, tool loop or OCR page. Never replay already emitted text or tools. */
internal class ModelSession(
    private val primary: ModelTarget,
    private val backup: ModelTarget?
) {
    private var committed = false
    var active = primary
        private set
    val backupSummary: String? get() = if (active == primary) null else "备用 · ${active.label}"

    fun stream(open: suspend (ModelTarget) -> Flow<LlmEvent>): Flow<LlmEvent> = flow {
        if (backup == null || committed || active != primary) {
            emitAll(open(active))
            return@flow
        }
        fun attempt(target: ModelTarget) = flow {
            currentCoroutineContext().ensureActive()
            val leading = StringBuilder()
            open(target).collect { event ->
                if (!committed) {
                    if (event is LlmEvent.Done) return@collect
                    if (event is LlmEvent.TextDelta && event.text.isBlank()) {
                        leading.append(event.text)
                        return@collect
                    }
                    committed = true
                    if (leading.isNotEmpty()) emit(LlmEvent.TextDelta(leading.toString()))
                }
                emit(event)
            }
            check(committed) { "模型没有返回有效内容" }
        }
        // Flow.catch handles transport errors only. Downstream UI and persistence failures
        // must propagate directly, without resubmitting the user's question.
        emitAll(attempt(primary).catch { first ->
            if (first !is Exception || first is CancellationException || committed) throw first
            currentCoroutineContext().ensureActive()
            active = backup
            emitAll(attempt(backup).catch { second ->
                if (second !is Exception || second is CancellationException) throw second
                currentCoroutineContext().ensureActive()
                throw IllegalStateException(
                    "主模型请求失败（${first.message ?: "未知错误"}），备用模型 ${backup.model} 也失败（${second.message ?: "未知错误"}）",
                    second
                )
            })
        })
    }
}
