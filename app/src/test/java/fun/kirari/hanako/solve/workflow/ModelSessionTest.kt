package `fun`.kirari.hanako.solve.workflow

import `fun`.kirari.hanako.core.data.*
import `fun`.kirari.llm.core.LlmEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test
import java.net.SocketTimeoutException

class ModelSessionTest {
    private val main = ModelTarget(ModelProviderConfig(id = "one"), "fast")
    private val backup = ModelTarget(ModelProviderConfig(id = "two"), "reliable")

    @Test
    fun settingsRoundTrip_keepsIndependentModelsAndDropsRemovedOrDuplicateSelections() {
        val original = AppSettings(
            providers = listOf(main.remote, backup.remote),
            textModelSelection = ModelSelection("one", "fast"),
            visionModelSelection = ModelSelection("one", "fast"),
            backupModels = mapOf(
                ModelPurpose.TEXT to ModelSelection("one", "fast "),
                ModelPurpose.VISION to ModelSelection("two", "fast"),
                ModelPurpose.OCR to ModelSelection(LOCAL_OCR_PROVIDER_ID, LOCAL_OCR_MODEL_ID)
            )
        )
        val saved = Json.decodeCompatibleAppSettings(Json.encodeToString(original))
        assertNull(saved.backupFor(ModelPurpose.TEXT))
        assertEquals("two", ProcessingPipeline().resolveModels(saved).answerBackup()?.remote?.id)
        val removed = saved.copy(providers = listOf(main.remote)).normalize()
        assertEquals(setOf(ModelPurpose.OCR), removed.backupModels.keys)
        assertEquals(original.visionModelSelection, removed.visionModelSelection)
        assertTrue(Json.decodeCompatibleAppSettings("{}").backupModels.isEmpty())
    }

    @Test
    fun timeoutAndEmptyStream_retryOnce_thenKeepBackupAcrossToolPasses() = runTest {
        for (timeout in listOf(true, false)) {
            val session = ModelSession(main, backup)
            val calls = mutableListOf<ModelTarget>()
            val tool = LlmEvent.ToolCall("id", "web_search", JsonObject(emptyMap()))
            val events = session.stream { target ->
                calls += target
                if (target == main) flow {
                    emit(LlmEvent.TextDelta("  "))
                    if (timeout) throw SocketTimeoutException()
                    emit(LlmEvent.Done)
                } else flowOf(tool, LlmEvent.Done)
            }.toList()
            assertEquals(listOf(tool, LlmEvent.Done), events)
            session.stream { target -> calls += target; flowOf(LlmEvent.TextDelta("answer")) }.toList()
            assertEquals(listOf(main, backup, backup), calls)
        }
    }

    @Test
    fun cancellationPartialTextAndToolCalls_neverReplayTheQuestion() = runTest {
        for (event in listOf(null, LlmEvent.TextDelta("partial"), LlmEvent.ToolCall("x", "tool", JsonObject(emptyMap())))) {
            val calls = mutableListOf<ModelTarget>()
            val failure = if (event == null) CancellationException("stop") else IllegalStateException("disconnect")
            val thrown = runCatching {
                ModelSession(main, backup).stream { target ->
                    calls += target
                    flow {
                        if (event != null) emit(event)
                        throw failure
                    }
                }.toList()
            }.exceptionOrNull()
            assertSame(failure, thrown)
            assertEquals(listOf(main), calls)
        }
    }

    @Test
    fun bothFailed_stopsAfterBackup_andDownstreamFailuresDoNotRetry() = runTest {
        val attempts = mutableListOf<ModelTarget>()
        val failure = runCatching {
            ModelSession(main, backup).stream { target ->
                attempts += target
                error("unavailable")
            }.toList()
        }.exceptionOrNull()
        assertTrue(failure?.message.orEmpty().contains("备用模型"))
        assertEquals(listOf(main, backup), attempts)
        attempts.clear()
        val uiError = IllegalArgumentException("UI")
        val thrown = runCatching {
            ModelSession(main, backup).stream { target ->
                attempts += target
                flowOf(LlmEvent.TextDelta("text"))
            }.collect { throw uiError }
        }.exceptionOrNull()
        assertSame(uiError, thrown)
        assertEquals(listOf(main), attempts)
    }
}
