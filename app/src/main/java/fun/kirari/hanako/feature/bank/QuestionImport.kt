package `fun`.kirari.hanako.feature.bank

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

internal data class ImportedQuestion(val question: String, val answer: String)
internal data class ImportPreview(
    val items: List<ImportedQuestion>,
    val invalid: Int,
    val duplicates: Int,
    val invalidLines: List<Int> = emptyList(),
    val ambiguousLines: List<Int> = emptyList()
)

private const val MAX_BYTES = 4 * 1024 * 1024
private const val MAX_FIELD_CHARS = 32_000
private val number = Regex("""^(?:第\s*\d+\s*题[：:]?|\d+[.．、)）](?!\d))\s*""")
private val questionMark = Regex("""^(?:【(?:题目|题干|问题)】[：:]?|(?:题目|题干|问题|问|Q)\s*[：:])\s*""")
private val answerMark = Regex("""(?:【(?:参考答案|正确答案|答案|解答|答)】[：:]?|(?:参考答案|正确答案|答案|解答|答)\s*[：:])\s*""")
private val englishAnswer = Regex("""^A\s*[：:]\s*""")

internal fun readQuestionText(input: InputStream): String {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        require(bytes.size() + count <= MAX_BYTES) { "单个 TXT 不能超过 4 MB，请分批导入" }
        bytes.write(buffer, 0, count)
    }
    val data = bytes.toByteArray()
    fun decode(charset: Charset) = charset.newDecoder().decode(ByteBuffer.wrap(data)).toString()
    val utf16 = data.size >= 2 && (
        (data[0] == 0xFE.toByte() && data[1] == 0xFF.toByte()) ||
            (data[0] == 0xFF.toByte() && data[1] == 0xFE.toByte())
        )
    val text = try {
        if (utf16) decode(Charsets.UTF_16) else decode(Charsets.UTF_8)
    } catch (_: CharacterCodingException) {
        try {
            decode(Charset.forName("GB18030"))
        } catch (_: CharacterCodingException) {
            throw IllegalArgumentException("无法识别文件编码，请另存为 UTF-8 文本")
        }
    }
    require('\u0000' !in text) { "请选择纯文本 TXT 文件" }
    return text.removePrefix("\uFEFF")
}

/** A blank line, new question label or next numbered question ends the current pair. */
internal fun parseQuestions(text: String): ImportPreview {
    val items = linkedSetOf<ImportedQuestion>()
    val invalidLines = mutableListOf<Int>()
    val ambiguousLines = mutableListOf<Int>()
    var firstLine = 0
    var steps = false
    var duplicates = 0
    var started = false
    var answering = false
    var english = false
    var numbered = false
    var separated = false
    val question = StringBuilder()
    val answer = StringBuilder()

    fun finish() {
        if (!started) return
        val q = question.trim().toString()
        val a = answer.trim().toString()
        if (q.isEmpty() || a.isEmpty() || q.length > MAX_FIELD_CHARS || a.length > MAX_FIELD_CHARS) invalidLines += firstLine
        else if (!items.add(ImportedQuestion(q, a))) duplicates++
        question.clear()
        answer.clear()
        started = false
        answering = false
        english = false
        numbered = false
        steps = false
    }

    val lines = text.removePrefix("\uFEFF").lineSequence().map { it.trim() }.toList()
    // Look ahead only until the next boundary so a missing answer cannot take a later question's key.
    fun hasOwnAnswer(index: Int): Boolean {
        for (next in index until lines.size) {
            val candidate = lines[next]
            if (next > index && (candidate.isEmpty() || number.containsMatchIn(candidate) ||
                    questionMark.containsMatchIn(candidate))) return false
            if ('\t' in candidate || answerMark.containsMatchIn(candidate)) return true
        }
        return false
    }
    for ((index, raw) in lines.withIndex()) {
        val line = raw
        if (line.isBlank()) {
            if (answering) finish() else separated = started
            continue
        }
        // An unfinished pair must not absorb the next question. Allow a spacer before its answer.
        if (separated && !answerMark.matchesAt(line, 0) && !(english && englishAnswer.matchesAt(line, 0))) finish()
        separated = false
        val prefix = number.find(line)
        val body = line.substring(prefix?.value?.length ?: 0)
        val label = questionMark.find(body)
        if (label != null) {
            finish()
        } else if (numbered && prefix != null) {
            when {
                !answering || hasOwnAnswer(index) -> finish()
                steps || answer.isBlank() || number.containsMatchIn(answer.toString().trimStart()) -> steps = true
                else -> {
                    // A numbered line without its own key may be a list or an incomplete question.
                    ambiguousLines += index + 1
                    steps = true
                }
            }
        }
        if (!started) {
            firstLine = index + 1
            numbered = prefix != null
            english = label?.value?.startsWith('Q') == true
            started = true
        }
        val content = if (label == null) line else body.substring(label.value.length)
        val marker = when {
            answering -> null
            english -> englishAnswer.find(content) ?: answerMark.find(content)
            else -> answerMark.find(content)
        }
        when {
            marker != null -> {
                question.appendLine(content.substring(0, marker.range.first))
                answer.appendLine(content.substring(marker.range.last + 1))
                answering = true
            }
            !answering && '\t' in content -> {
                question.appendLine(content.substringBefore('\t'))
                answer.appendLine(content.substringAfter('\t'))
                finish()
            }
            answering -> answer.appendLine(content)
            else -> question.appendLine(content)
        }
    }
    finish()
    return ImportPreview(items.toList(), invalidLines.size, duplicates, invalidLines, ambiguousLines)
}
