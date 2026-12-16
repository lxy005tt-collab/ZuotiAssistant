package `fun`.kirari.hanako.solve.workflow

import `fun`.kirari.hanako.core.model.ProcessingEvent
import `fun`.kirari.hanako.core.data.ModelProviderConfig
import `fun`.kirari.hanako.core.data.ModelPurpose
import `fun`.kirari.hanako.core.debug.AppDebugLogStore
import `fun`.kirari.hanako.platform.capture.ocr.LocalOcrManager
import `fun`.kirari.hanako.core.network.UnifiedLLMClient
import `fun`.kirari.hanako.solve.workflow.NodeResult
import `fun`.kirari.hanako.solve.workflow.WorkflowContext
import `fun`.kirari.hanako.solve.workflow.WorkflowNode
import `fun`.kirari.llm.core.LlmEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.flow

internal class OcrNode(
    private val unifiedClient: UnifiedLLMClient,
    private val localOcrManager: LocalOcrManager
) : WorkflowNode<OcrNodeInput, OcrNodeOutput> {
    override val id: String = "ocr"

    override suspend fun run(input: OcrNodeInput, ctx: WorkflowContext): NodeResult<OcrNodeOutput> {
        val models = input.models
        var target = ModelTarget(if (models.usingLocalOcr) null else requireNotNull(models.ocrProvider), models.ocrModel)
        var backup = models.backups[ModelPurpose.OCR]
        var backupSummary: String? = null
        val pageTexts = input.capturedImages.bitmaps.map { bitmap ->
            val session = ModelSession(target, backup)
            var encoded: String? = null
            var page = ""
            // OCR is not displayed until the entire page has been read.
            session.stream { endpoint ->
                flow {
                    val text = if (endpoint.provider == null) {
                        withContext(Dispatchers.Default) { localOcrManager.recognize(bitmap) }
                    } else {
                        val image = encoded ?: bitmap.toBase64Jpeg().also { encoded = it }
                        collectTextStream(
                            provider = endpoint.provider,
                            model = endpoint.model,
                            systemPrompt = models.assistant.ocrPrompt,
                            userPrompt = "请执行 OCR。",
                            imagesBase64 = listOf(image),
                            firstDeltaTimeoutMillis = models.firstDeltaTimeoutMillis,
                        )
                    }
                    emit(LlmEvent.TextDelta(text))
                }
            }.collect { if (it is LlmEvent.TextDelta) page = it.text }
            if (session.backupSummary != null) {
                target = session.active
                backup = null
                backupSummary = target.label
            }
            page
        }
        val combinedText = pageTexts.joinToString("\n\n---\n\n")
        AppDebugLogStore.i("HanakoOcrNode", "ocr complete pages=${pageTexts.size} length=${combinedText.length}")
        return NodeResult(
            output = OcrNodeOutput(
                text = combinedText,
                pageTexts = pageTexts,
                providerInfo = target.provider?.name ?: "local",
                backupSummary = backupSummary
            ),
            events = listOf(ProcessingEvent(title = "OCR 完成", detail = "已提取 ${combinedText.length} 个字符")),
            checkpointSummary = "ocr text ${combinedText.length} chars"
        )
    }

    private suspend fun collectTextStream(
        provider: ModelProviderConfig,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        imagesBase64: List<String>,
        firstDeltaTimeoutMillis: Long,
    ): String {
        val text = StringBuilder()
        unifiedClient.stream(
            provider = provider,
            model = model,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            imagesBase64 = imagesBase64,
            firstDeltaTimeoutMillis = firstDeltaTimeoutMillis,
        ).collect { event ->
            if (event is LlmEvent.TextDelta) {
                text.append(event.text)
            }
        }
        return text.toString()
    }
}
