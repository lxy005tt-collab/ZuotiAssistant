package `fun`.kirari.hanako.feature.history.application

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.CompositionLocalProvider
import `fun`.kirari.hanako.core.ui.richtext.CardFormulas
import `fun`.kirari.hanako.core.ui.richtext.LocalCardFormulas
import `fun`.kirari.hanako.core.ui.image.writePng
import android.view.ViewGroup
import `fun`.kirari.hanako.core.data.HistoryCommandResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import `fun`.kirari.hanako.core.data.HistoryRecordMetadata
import `fun`.kirari.hanako.core.data.QuestionCardArtifact
import `fun`.kirari.hanako.core.data.SettingsRepository
import `fun`.kirari.hanako.core.data.historyMetadataFor
import `fun`.kirari.hanako.core.model.ProcessingResult
import `fun`.kirari.hanako.core.model.latestAnswerText
import `fun`.kirari.hanako.core.ui.richtext.MarkdownLatexText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.text.DateFormat
import java.util.Date

class QuestionCardExporter(
    private val context: Context,
    private val repository: SettingsRepository
) {
    private val exportLock = Mutex()
    private val cards get() = File(context.filesDir, "history_cards")
    private fun directory(id: String): File {
        require(id.isNotBlank() && id != "." && id != ".." && File(id).name == id)
        return File(cards, id)
    }

    suspend fun deleteArtifacts(historyId: String) = withContext(Dispatchers.IO) {
        exportLock.withLock { directory(historyId).deleteRecursively() }
    }

    suspend fun deleteAllArtifacts() = withContext(Dispatchers.IO) {
        exportLock.withLock { cards.deleteRecursively() }
    }

    suspend fun export(host: ViewGroup, historyId: String): Result<QuestionCardArtifact> = try {
        exportLock.withLock {
            val settings = repository.read()
            val result = settings.history.firstOrNull { it.id == historyId } ?: error("题目已删除")
            val metadata = settings.historyMetadataFor(result)
            val file = File(directory(historyId), "${UUID.randomUUID()}.png")
            var committed = false
            try {
                val bitmap = withContext(Dispatchers.Main.immediate) { render(host, result, metadata) }
                val artifact = try {
                    withContext(Dispatchers.IO) {
                        file.parentFile?.mkdirs()
                        FileOutputStream(file).use { bitmap.writePng(it) }
                        QuestionCardArtifact(
                            id = file.nameWithoutExtension,
                            contentRevision = metadata.contentRevision,
                            path = file.absolutePath,
                            widthPx = bitmap.width,
                            heightPx = bitmap.height,
                            themeMode = "current-material-you",
                            createdAtMillis = System.currentTimeMillis()
                        )
                    }
                } finally {
                    bitmap.recycle()
                }
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                    val update = repository.updateHistoryMetadata(historyId) {
                        check(it.contentRevision == metadata.contentRevision) { "内容已更新，请重新创建题卡" }
                        it.copy(questionCard = artifact)
                    }
                    check(update == HistoryCommandResult.Success) { "题目已删除" }
                    committed = true
                    metadata.questionCard?.path?.let { path ->
                        val old = File(path)
                        if (old.parentFile == file.parentFile && old != file && old.extension == "png") old.delete()
                    }
                }
                Result.success(artifact)
            } finally {
                if (!committed) withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { file.delete() }
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Result.failure(error)
    }

    private suspend fun render(host: ViewGroup, result: ProcessingResult, metadata: HistoryRecordMetadata): Bitmap {
        check(host.isAttachedToWindow) { "页面已关闭，请重试" }
        val widthPx = (host.resources.displayMetrics.density * 420f).toInt().coerceIn(1080, 1600)
        val formulas = CardFormulas()
        val composeView = ComposeView(host.context).apply {
            visibility = android.view.View.INVISIBLE
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        try {
            composeView.setContent {
                CompositionLocalProvider(LocalCardFormulas provides formulas) {
                    MaterialTheme {
                        QuestionCardContent(
                            title = when (val title = metadata.title) {
                                `fun`.kirari.hanako.core.data.HistoryTitle.Assistant -> result.assistantName
                                is `fun`.kirari.hanako.core.data.HistoryTitle.Custom -> title.text.ifBlank { result.assistantName }
                                is `fun`.kirari.hanako.core.data.HistoryTitle.AiSummary -> title.text.ifBlank { result.assistantName }
                            },
                            assistantName = result.assistantName,
                            answer = result.latestAnswerText(),
                            question = result.questionText,
                            createdAtMillis = result.createdAtMillis
                        )
                    }
                }
            }
            // Attach to the activity tree for its lifecycle, saved state and window recomposer.
            host.addView(composeView, 0, ViewGroup.LayoutParams(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT))
            val widthSpec = android.view.View.MeasureSpec.makeMeasureSpec(widthPx, android.view.View.MeasureSpec.EXACTLY)
            val heightSpec = android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED)
            composeView.measure(widthSpec, heightSpec)
            formulas.awaitLayout()
            check(composeView.isAttachedToWindow) { "页面已关闭，请重试" }
            composeView.visibility = android.view.View.VISIBLE
            composeView.forceLayout()
            composeView.measure(widthSpec, heightSpec)
            val heightPx = composeView.measuredHeight.coerceAtLeast(1)
            require(heightPx < 24_000 && widthPx.toLong() * heightPx * 4 <= MAX_BITMAP_BYTES) { "题目卡片过长，请分段导出" }
            composeView.layout(0, 0, widthPx, heightPx)
            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            try {
                composeView.draw(Canvas(bitmap))
                return bitmap
            } catch (failure: Throwable) {
                bitmap.recycle()
                throw failure
            }
        } finally {
            if (composeView.parent === host) host.removeView(composeView)
            composeView.disposeComposition()
        }
    }

    private companion object {
        const val MAX_BITMAP_BYTES = 48L * 1024 * 1024
    }
}

@Composable
private fun QuestionCardContent(
    title: String,
    assistantName: String,
    answer: String,
    question: String,
    createdAtMillis: Long
) {
    androidx.compose.foundation.layout.Column(
        modifier = androidx.compose.ui.Modifier
            .background(MaterialTheme.colorScheme.surface)
            .padding(28.dp)
    ) {
        androidx.compose.material3.Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        androidx.compose.material3.Text(assistantName + " · " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(createdAtMillis)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (question.isNotBlank()) {
            androidx.compose.material3.Text("题目", style = MaterialTheme.typography.titleMedium, modifier = androidx.compose.ui.Modifier.padding(top = 20.dp))
            MarkdownLatexText(question, modifier = androidx.compose.ui.Modifier.padding(top = 8.dp))
        }
        androidx.compose.material3.Text("答案", style = MaterialTheme.typography.titleMedium, modifier = androidx.compose.ui.Modifier.padding(top = 20.dp))
        MarkdownLatexText(answer.ifBlank { "暂无答案" }, modifier = androidx.compose.ui.Modifier.padding(top = 8.dp))
    }
}
