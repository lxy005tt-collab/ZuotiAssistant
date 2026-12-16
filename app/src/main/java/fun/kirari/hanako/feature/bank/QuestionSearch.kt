package `fun`.kirari.hanako.feature.bank

import `fun`.kirari.hanako.core.data.HistoryRecordMetadata
import `fun`.kirari.hanako.core.data.HistoryTitle
import `fun`.kirari.hanako.core.model.ProcessingResult
import `fun`.kirari.hanako.core.ui.richtext.unwrapCopyMarkers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class QuestionSource(val label: String) {
    ALL("全部"), IMPORT("导入"), HISTORY("历史")
}

internal data class QuestionEntry(
    val id: String,
    val question: String,
    val answer: String,
    val historyId: String? = null,
    val title: String = "",
    val category: String? = null
) {
    val source get() = if (historyId == null) QuestionSource.IMPORT else QuestionSource.HISTORY
}

// Keep one result per turn. A follow-up match must show that turn's answer.
internal fun historyQuestions(
    history: List<ProcessingResult>,
    metadata: List<HistoryRecordMetadata>
): List<QuestionEntry> = buildList {
    val titles = metadata.associate { meta ->
        meta.historyId to when (val title = meta.title) {
            is HistoryTitle.AiSummary -> title.text
            is HistoryTitle.Custom -> title.text
            HistoryTitle.Assistant -> ""
        }
    }
    history.forEach { item ->
        item.followUpTurns.asReversed().forEach { turn ->
            val question = turn.extractedText.ifBlank {
                if (turn.screenshotPaths.isEmpty()) turn.userText else ""
            }
            val answer = turn.assistantVersions.lastOrNull()?.text ?: turn.assistantText
            if (answer.isNotBlank()) {
                add(QuestionEntry("turn:${item.id}:${turn.id}", question, unwrapCopyMarkers(answer), item.id))
            }
        }
        val answer = item.answerVersions.lastOrNull()?.text ?: item.answer.ifBlank { item.automationAction?.text.orEmpty() }
        if (answer.isNotBlank()) {
            add(QuestionEntry("history:${item.id}", item.questionText, unwrapCopyMarkers(answer), item.id, titles[item.id].orEmpty()))
        }
    }
}

// Fold typography without losing operators, decimal points, or superscripts in math questions.
private fun Char.searchChar(): Char? {
    val c = if (this in '！'..'～') this - 0xfee0 else this
    return when {
        c.isWhitespace() || c in "。、,!?;:「」“”‘’" -> null
        else -> c.lowercaseChar()
    }
}

private fun String.searchText() = buildString(length) {
    for (ch in this@searchText) ch.searchChar()?.let { append(it) }
}

internal class IndexedQuestion(val entry: QuestionEntry) {
    val question = entry.question.searchText()
    val title = entry.title.searchText()
    val answer = entry.answer.searchText()
}

internal class QuestionQuery(input: String) {
    private val phrase = input.searchText()
    val isEmpty get() = phrase.isEmpty()
    private val terms = input.trim().split(Regex("\\s+")).map { it.searchText() }.filter { it.isNotEmpty() }.distinct()

    private fun rank(row: IndexedQuestion): Int = when {
        phrase.isEmpty() -> 0
        row.question == phrase || row.title == phrase -> 0
        row.question.startsWith(phrase) || row.title.startsWith(phrase) -> 1
        phrase in row.question || phrase in row.title -> 2
        terms.size > 1 && terms.all { it in row.question || it in row.title } -> 3
        phrase in row.answer -> 4
        terms.size > 1 && terms.all { it in row.question || it in row.title || it in row.answer } -> 5
        else -> -1
    }

    // Preserve source order for equal matches without sorting the entire bank.
    suspend fun match(rows: List<IndexedQuestion>, source: QuestionSource, category: String? = null): List<QuestionEntry> {
        val buckets = List(6) { mutableListOf<QuestionEntry>() }
        val context = currentCoroutineContext()
        rows.forEachIndexed { index, row ->
            if (index % 128 == 0) context.ensureActive()
            if ((source == QuestionSource.ALL || source == row.entry.source) &&
                (category == null || row.entry.category == category)) {
                val priority = rank(row)
                if (priority >= 0) buckets[priority].add(row.entry)
            }
        }
        return buckets.flatten()
    }

    // Only build the original character offsets for the snippets currently on screen.
    fun preview(text: String, limit: Int): QuestionPreview {
        if (phrase.isEmpty()) return QuestionPreview(text.take(limit))
        val positions = IntArray(text.length)
        val folded = buildString {
            text.forEachIndexed { i, ch ->
                ch.searchChar()?.let {
                    positions[length] = i
                    append(it)
                }
            }
        }
        val hits = terms.mapNotNull { term ->
            val start = folded.indexOf(term)
            if (start < 0) null else positions[start]..positions[start + term.lastIndex]
        }
        if (hits.isEmpty()) return QuestionPreview(text.take(limit))
        val from = (hits.minOf { it.first } - 10).coerceAtLeast(0)
        val to = minOf(text.length, from + limit)
        return QuestionPreview(
            text.substring(from, to),
            hits.filter { it.first < to }.map { (it.first - from)..(minOf(it.last, to - 1) - from) },
            from > 0
        )
    }
}

internal data class QuestionPreview(val text: String, val highlights: List<IntRange> = emptyList(), val ellipsis: Boolean = false)
