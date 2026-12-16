package `fun`.kirari.hanako.feature.overlay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `fun`.kirari.hanako.core.ui.richtext.MarkdownLatexText
import `fun`.kirari.hanako.core.ui.theme.AnswerTextSize
import `fun`.kirari.hanako.feature.bank.IndexedQuestion
import `fun`.kirari.hanako.feature.bank.QuestionBrowserState
import `fun`.kirari.hanako.feature.bank.QuestionEntry
import `fun`.kirari.hanako.feature.bank.QuestionQuery
import `fun`.kirari.hanako.feature.bank.QuestionSource
import `fun`.kirari.hanako.feature.bank.annotated
import `fun`.kirari.hanako.feature.overlay.window.CompactPanelLayout
import `fun`.kirari.hanako.platform.clipboard.copyToClipboardWithToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.withContext

@Composable
internal fun OverlayQuestionMatches(
    state: QuestionBrowserState,
    layout: CompactPanelLayout,
    answerSize: Int,
    onContentHeightChanged: (Int) -> Unit
) {
    val query = remember(state.input) { QuestionQuery(state.input) }
    if (query.isEmpty) {
        SideEffect { onContentHeightChanged(0) }
        return
    }

    // Subscribe once per search session. Editing the text only filters the in-memory index.
    var failed by remember { mutableStateOf(false) }
    val index by produceState<List<IndexedQuestion>?>(null, state.repository) {
        state.repository.entries.catch { failed = true }.collect { value = it }
    }
    val rows by produceState<Pair<QuestionQuery, List<QuestionEntry>>?>(null, query, index) {
        val source = index ?: return@produceState
        if (source.size > 500) delay(70)
        value = query to withContext(Dispatchers.Default) { query.match(source, QuestionSource.IMPORT) }
    }
    val shown = rows
    if (!failed && shown == null) {
        SideEffect { onContentHeightChanged(0) }
        return
    }
    val matches = shown?.second
    val displayedQuery = shown?.first ?: query
    val waiting = query !== displayedQuery

    val density = LocalDensity.current
    val inset = with(density) { layout.searchInset.toDp() }
    val limit = with(density) { layout.maxSearchHeight.toDp() }
    val selected = state.selectedId?.let { id -> matches?.firstOrNull { it.id == id } }
    val listState = key(displayedQuery) { rememberLazyListState() }

    // Measure independently of the previous frame, including a header-only window.
    // The scrollable child is always bounded by the available space above the IME.
    val body = Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true)
        .onSizeChanged { onContentHeightChanged(it.height) }
        .heightIn(max = limit)
        .padding(start = inset, end = inset, bottom = inset)
        .clip(RoundedCornerShape(10.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer)
    when {
        failed || matches.isNullOrEmpty() -> Box(body.padding(horizontal = 8.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center) {
            Text(if (failed) "题库读取失败" else "未找到匹配题目", style = MaterialTheme.typography.bodySmall)
        }
        selected != null -> QuestionAnswer(selected, answerSize, body, onBack = { state.backToList() })
        else -> {
            val rowHeight = with(density) { maxOf(48.dp, 34.sp.toDp() + 12.dp) }
            LazyColumn(body.heightIn(max = rowHeight * 2).alpha(if (waiting) 0.55f else 1f), state = listState) {
                items(matches, key = { it.id }) { entry ->
                    val question = remember(entry, displayedQuery) { displayedQuery.preview(entry.question.ifBlank { entry.title }, 80) }
                    val answer = remember(entry, displayedQuery) { displayedQuery.preview(entry.answer, 80) }
                    Column(Modifier.fillMaxWidth().height(rowHeight)
                        .clickable(enabled = !waiting, role = Role.Button) { state.selectedId = entry.id }
                        .padding(horizontal = 10.dp), verticalArrangement = Arrangement.Center) {
                        Text(question.annotated(), fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(answer.annotated(), fontSize = 12.sp, lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionAnswer(entry: QuestionEntry, answerSize: Int, modifier: Modifier, onBack: () -> Unit) {
    val context = LocalContext.current
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 4.dp).padding(bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回匹配结果", Modifier.size(18.dp))
            }
            Text("答案", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            IconButton(modifier = Modifier.size(36.dp), onClick = {
                copyToClipboardWithToast(context, "答案", entry.answer, "已复制答案")
            }) {
                Icon(Icons.Default.ContentCopy, "复制答案", Modifier.size(17.dp))
            }
        }
        Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AnswerTextSize(answerSize) { MarkdownLatexText(entry.answer, Modifier.fillMaxWidth()) }
            if (entry.question.isNotBlank()) {
                HorizontalDivider()
                Text(entry.question, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
