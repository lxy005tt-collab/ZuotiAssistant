package `fun`.kirari.hanako.solve.workflow

import android.content.Context
import android.graphics.Bitmap
import `fun`.kirari.hanako.core.model.saveToHistoryFile
import `fun`.kirari.hanako.solve.workflow.NodeResult
import `fun`.kirari.hanako.solve.workflow.WorkflowContext
import `fun`.kirari.hanako.solve.workflow.WorkflowNode
import java.util.UUID

internal class CapturePersistNode(
    private val appContext: Context
) : WorkflowNode<List<Bitmap>, CapturedImages> {
    override val id: String = "capture_persist"

    override suspend fun run(input: List<Bitmap>, ctx: WorkflowContext): NodeResult<CapturedImages> {
        val historyId = UUID.randomUUID().toString()
        val screenshotPaths = mutableListOf<String>()
        try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                input.forEachIndexed { index, bitmap ->
                    screenshotPaths += bitmap.saveToHistoryFile(appContext, "${historyId}_$index")
                }
            }
        } catch (error: Throwable) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
                `fun`.kirari.hanako.core.model.deleteHistoryScreenshots(appContext.filesDir, screenshotPaths.toSet())
            }
            throw error
        }
        return NodeResult(
            output = CapturedImages(
                historyId = historyId,
                bitmaps = input,
                screenshotPaths = screenshotPaths
            ),
            artifacts = screenshotPaths.mapIndexed { index, path -> "screenshot_$index" to path }.toMap(),
            checkpointSummary = "saved ${screenshotPaths.size} screenshots"
        )
    }
}
