package `fun`.kirari.hanako.feature.overlay.window

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import `fun`.kirari.hanako.core.data.AppSettings
import `fun`.kirari.hanako.feature.bank.*
import `fun`.kirari.hanako.feature.overlay.ui.CompactOverlaySettings
import `fun`.kirari.hanako.feature.overlay.ui.OverlayQuestionMatches
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class OverlaySearchDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    // SQLiteOpenHelper uses an isolated in-memory database for a null name.
    private val bank = QuestionBankRepository(context, databaseName = null)
    private val density = context.resources.displayMetrics.density

    @After fun close() = bank.close()

    private fun layout(settings: AppSettings, room: Int = 500) = compactPanelLayout(
        settings.floatingWindow, density, 1f, (60 * density).toInt(), (40 * density).toInt(),
        (54 * density).toInt(), (320 * density).toInt(), (room * density).toInt()
    )

    @Test fun fewerActionsShrinkTheMenuAndRemoveHiddenItems() {
        val settings = mutableStateOf(AppSettings())
        compose.setContent {
            val sizes = layout(settings.value)
            MaterialTheme {
                Box(Modifier.size((sizes.width / density).dp, (sizes.menuHeight / density).dp)) {
                    CompactOverlaySettings(settings.value, sizes) {}
                }
            }
        }
        compose.onNodeWithText("联网").assertIsDisplayed()
        val before = layout(settings.value)
        compose.runOnIdle {
            val current = settings.value
            settings.value = current.copy(floatingWindow = current.floatingWindow.copy(hiddenTools = setOf("web", "region")))
        }
        compose.onNodeWithText("联网").assertDoesNotExist()
        compose.onNodeWithText("区域").assertDoesNotExist()
        compose.onNodeWithText("答案").assertIsDisplayed()
        val after = layout(settings.value)
        assertTrue(after.width < before.width && after.menuHeight <= before.menuHeight)
    }

    @Test fun fastTypingScrollingImeAndClearRespectAvailableSpace() {
        runBlocking { bank.insert((1..520).map { ImportedQuestion("样题$it", "解答$it") }, "临时测试") }
        val browser = QuestionBrowserState(bank)
        val settings = AppSettings()
        val room = mutableStateOf(500)
        val height = AtomicInteger(-1)
        compose.setContent {
            MaterialTheme {
                Column(Modifier.width(260.dp)) {
                    QuestionSearchField(browser, Modifier.height(36.dp), onActivate = {})
                    OverlayQuestionMatches(browser, layout(settings, room.value), 16) { height.set(it) }
                }
            }
        }
        val input = compose.onNode(hasSetTextAction())
        input.performClick().performTextInput("样题")
        compose.waitUntil(5000) { height.get() > 0 }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(300)
        compose.onNodeWithText("样题301").assertIsDisplayed()
        input.performTextReplacement("样题5")
        input.performTextReplacement("样题520")
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("解答520").fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle { room.value = 115 }
        compose.waitUntil(5000) { height.get() in 1..layout(settings, 115).maxSearchHeight }
        input.performImeAction()
        input.assertIsNotFocused()
        compose.onNodeWithContentDescription("清空搜索").performClick()
        compose.waitUntil(5000) { height.get() == 0 }
        input.assertIsFocused()
        compose.onNodeWithText("解答520").assertDoesNotExist()
        compose.onNodeWithText("题库分类").assertDoesNotExist()
    }
}
