package `fun`.kirari.hanako.feature.bank

import `fun`.kirari.hanako.core.data.HistoryRecordMetadata
import `fun`.kirari.hanako.core.data.HistoryTitle
import `fun`.kirari.hanako.core.model.AnswerVersion
import `fun`.kirari.hanako.core.model.FollowUpTurn
import `fun`.kirari.hanako.core.model.ProcessingResult
import `fun`.kirari.hanako.core.model.ProcessingRoute
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionBankTest {
    @Test
    fun emptyOverlayQuery_ignoresPunctuationWithoutDiscardingMathOperators() {
        assertTrue(QuestionQuery(" ！？ 、  ").isEmpty)
        assertTrue(!QuestionQuery("＋").isEmpty)
        assertTrue(!QuestionQuery("x²").isEmpty)
    }

    @Test
    fun paste_preservesOptionsAndExplanations_andReportsIncompleteAndRepeatedPairs() {
        val text = """
            1、下列哪项是质数？
            A: 4
            B: 7
            【正确答案】B
            解析：7 只有两个正因数。
            2、下列哪项是偶数？
            答案：4

            题干：水的化学式？ 参考答案：H₂O
            题目：水的化学式？
            答案：H₂O
            题目：缺答案
            题目：同题不同解
            答案：甲
            题目：同题不同解
            答案：乙
        """.trimIndent()
        val result = parseQuestions("\uFEFF" + text.replace("\n", "\r\n"))
        assertEquals(5, result.items.size)
        assertEquals(1, result.duplicates)
        assertEquals(1, result.invalid)
        assertTrue(result.items.first().question.endsWith("A: 4\nB: 7"))
        assertEquals("B\n解析：7 只有两个正因数。", result.items.first().answer)
        assertEquals(ImportedQuestion("水的化学式？", "H₂O"), result.items[2])
    }

    @Test
    fun numberedQuestions_doNotMergeMissingAnswersOrSplitNumberedSteps() {
        val missing = parseQuestions("1. 甲题\n2. 乙题\n答案：乙答")
        assertEquals(listOf(1), missing.invalidLines)
        assertEquals(listOf(ImportedQuestion("2. 乙题", "乙答")), missing.items)
        val steps = parseQuestions("1. 步骤题\n答案：\n1. 准备\n2. 执行\n\n2. 乙题\n答案：乙答")
        assertEquals(2, steps.items.size)
        assertEquals("1. 准备\n2. 执行", steps.items.first().answer)
        assertEquals(0, steps.invalid)
    }

    @Test
    fun missingAnswer_doesNotLeakIntoNextPair_andSpaceBeforeAnswerIsAllowed() {
        val parsed = parseQuestions("无答案的题\n\n第二题\n\n解答：第一行\n第二行\n\n第三题\t丙")
        assertEquals(1, parsed.invalid)
        assertEquals(listOf(ImportedQuestion("第二题", "第一行\n第二行"), ImportedQuestion("第三题", "丙")), parsed.items)
    }

    @Test
    fun txt_decodesCommonChineseEncodings_andRejectsBinaryAndOversizeInput() {
        val text = "地球的卫星\t月球\nQ: 2+2\nA: 4"
        for (charset in listOf(Charsets.UTF_8, Charsets.UTF_16, charset("GB18030"))) {
            val result = parseQuestions(readQuestionText(text.byteInputStream(charset)))
            assertEquals(listOf(ImportedQuestion("地球的卫星", "月球"), ImportedQuestion("2+2", "4")), result.items)
        }
        assertThrows(IllegalArgumentException::class.java) { readQuestionText("A\u0000B".byteInputStream()) }
        assertThrows(IllegalArgumentException::class.java) { readQuestionText(ByteArray(4 * 1024 * 1024 + 1).inputStream()) }
    }

    @Test
    fun typing_ranksQuestionAboveAnswer_andSupportsMultipleKeywordsAcrossFields() = runBlocking {
        val rows = listOf(
            QuestionEntry("answer", "植物如何制造养分", "光合作用", "history"),
            QuestionEntry("prefix", "光合 作用的条件", "光照"),
            QuestionEntry("exact", "光合作用？", "叶绿体"),
            QuestionEntry("part", "什么是光合作用", "略")
        ).map(::IndexedQuestion)
        suspend fun matches(input: String, source: QuestionSource = QuestionSource.ALL) =
            QuestionQuery(input).match(rows, source).map { it.id }
        assertEquals(listOf("exact", "prefix", "part", "answer"), matches("光合作用"))
        assertEquals(listOf("answer"), matches("光合 植物"))
        assertEquals(listOf("answer"), matches("光合", QuestionSource.HISTORY))
        assertEquals(listOf("prefix", "exact", "part"), matches("", QuestionSource.IMPORT))
        assertTrue(matches("光合作用 氮气").isEmpty())
    }

    @Test
    fun categoryFilter_doesNotMatchOtherBanksOrHistoryWithTheSameKeywords() = runBlocking {
        val rows = listOf(
            QuestionEntry("1", "光合作用在哪里进行", "叶绿体", category = "生物"),
            QuestionEntry("2", "光合作用的过程", "光反应", category = "生物实验"),
            QuestionEntry("3", "光合作用", "历史解答", historyId = "history"),
            QuestionEntry("4", "植物生命活动", "光合作用", category = "生物")
        ).map(::IndexedQuestion)
        val query = QuestionQuery("光合作用")
        assertEquals(listOf("1", "4"), query.match(rows, QuestionSource.IMPORT, "生物").map { it.id })
        assertEquals(4, query.match(rows, QuestionSource.ALL).size)
    }

    @Test
    fun snippet_includesLateMatchInOriginalTypography_andDistinguishesOperators() = runBlocking {
        val text = "上下文".repeat(80) + "Ａ Ｂ，Ｃ = 0.2 + 1"
        val query = QuestionQuery("abc")
        val preview = query.preview(text, 40)
        assertTrue(preview.ellipsis)
        assertEquals("Ａ Ｂ，Ｃ", preview.text.substring(preview.highlights.single()))
        val rows = listOf(IndexedQuestion(QuestionEntry("formula", text, "1.2")))
        assertTrue(QuestionQuery("0.2 - 1").match(rows, QuestionSource.ALL).isEmpty())
        assertTrue(QuestionQuery("02+1").match(rows, QuestionSource.ALL).isEmpty())
    }

    @Test
    fun history_searchesSavedTitleOcrAndLatestTurnAnswers_withoutPairingWrongTurns() = runBlocking {
        val result = ProcessingResult(
            id = "h", assistantName = "助手", route = ProcessingRoute.MULTIMODAL_DIRECT,
            answer = "旧答案", answerVersions = listOf(AnswerVersion("[copy:三角形]")),
            followUpTurns = listOf(
                FollowUpTurn(userText = "求周长", assistantVersions = listOf(AnswerVersion("12 厘米"))),
                FollowUpTurn(userText = "继续截图", screenshotPaths = listOf("p"), extractedText = "补图面积", assistantText = "6 平方厘米"),
                FollowUpTurn(userText = "还在生成", pendingAssistantText = "草稿")
            )
        )
        val rows = historyQuestions(listOf(result), listOf(
            HistoryRecordMetadata("h", title = HistoryTitle.Custom("几何练习"), lastActivityAtMillis = 1L)
        )).map(::IndexedQuestion)
        suspend fun answers(input: String) = QuestionQuery(input).match(rows, QuestionSource.HISTORY).map { it.answer }
        assertEquals(listOf("三角形"), answers("几何"))
        assertEquals(listOf("12 厘米"), answers("求周长"))
        assertEquals(listOf("6 平方厘米"), answers("补图"))
        assertEquals(listOf("6 平方厘米"), answers("平方厘米"))
        assertTrue(answers("旧答案").isEmpty())
        assertTrue(answers("草稿").isEmpty())
    }
}
