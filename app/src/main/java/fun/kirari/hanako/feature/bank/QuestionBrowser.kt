package `fun`.kirari.hanako.feature.bank

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `fun`.kirari.hanako.core.data.AppSettings
import `fun`.kirari.hanako.core.ui.richtext.MarkdownLatexText
import `fun`.kirari.hanako.core.ui.theme.AnswerTextSize
import `fun`.kirari.hanako.platform.clipboard.copyToClipboardWithToast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BankToolbarHeight = 48.dp

// The bank and history have independent data sources. History is opened explicitly.
internal class QuestionBrowserState(val repository: QuestionBankRepository) {
    var input by mutableStateOf("")
    var source by mutableStateOf(QuestionSource.IMPORT)
        private set
    var category by mutableStateOf<String?>(null)
        private set
    var selectedId by mutableStateOf<String?>(null)
    var marked by mutableStateOf<Set<String>?>(null)
    private var browsing by mutableStateOf(false)
    val overview get() = !browsing && input.isBlank() && source == QuestionSource.IMPORT
    val canGoBack get() = selectedId != null || marked != null || !overview

    fun backToList(): Boolean {
        if (selectedId == null) return false
        selectedId = null
        return true
    }

    fun back(): Boolean = when {
        backToList() -> true
        marked != null -> { marked = null; true }
        !overview -> { reset(); true }
        else -> false
    }

    fun browse(name: String?) {
        reset()
        browsing = true
        category = name
    }

    fun openHistory() {
        val query = input
        reset()
        input = query
        source = QuestionSource.HISTORY
    }

    fun reset() {
        input = ""
        selectedId = null
        marked = null
        browsing = false
        source = QuestionSource.IMPORT
        category = null
    }
}

private class BankIndex(val rows: List<IndexedQuestion>, val failed: Boolean = false)
private class Matches(val index: BankIndex, val input: String, val category: String?,
    val query: QuestionQuery, val rows: List<QuestionEntry>)

@Composable
internal fun QuestionBrowser(
    state: QuestionBrowserState,
    settings: AppSettings,
    onImport: (() -> Unit)? = null,
    onOpenHistory: ((String) -> Unit)? = null
) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val history = state.source == QuestionSource.HISTORY
    val input = state.input
    val category = state.category
    val overview = state.overview
    var retry by remember { mutableIntStateOf(0) }
    var moving by remember { mutableStateOf<Set<String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun stopTyping() {
        focus.clearFocus()
        keyboard?.hide()
    }
    // An empty search shows the folder list; do not fetch every question or read history on entry.
    val index by key(overview, history) {
        produceState<BankIndex?>(null, state.repository, retry,
            if (history) settings.history else null, if (history) settings.historyMetadata else null) {
            if (overview) return@produceState
            if (history) {
                value = withContext(Dispatchers.Default) {
                    BankIndex(historyQuestions(settings.history, settings.historyMetadata).map(::IndexedQuestion))
                }
            } else {
                state.repository.entries.catch { value = BankIndex(emptyList(), failed = true) }
                    .collect { value = BankIndex(it) }
            }
        }
    }
    val matches by key(overview, history, category) {
        produceState<Matches?>(null, index, input) {
            val current = index ?: return@produceState
            if (input.isNotEmpty() && current.rows.size > 500) delay(70)
            value = withContext(Dispatchers.Default) {
                val query = QuestionQuery(input)
                val source = if (history) QuestionSource.HISTORY else QuestionSource.IMPORT
                Matches(current, input, category, query, query.match(current.rows, source, category))
            }
        }
    }
    val results = matches
    val updating = results == null || results.input != input || results.category != category || results.index !== index
    val listState = key(results?.input, history, category) { rememberLazyListState() }
    val selected = remember(results, state.selectedId) {
        state.selectedId?.let { id -> results?.rows?.firstOrNull { it.id == id } }
    }
    LaunchedEffect(results) {
        if (results != null && selected == null) state.backToList()
    }
    moving?.let { ids ->
        CategoryPicker(state.repository, "将 ${ids.size} 道题移至", selected?.category ?: category,
            onDismiss = { moving = null }, onChoose = { target ->
                moving = null
                busy = true
                scope.launch {
                    try {
                        state.repository.moveQuestions(ids, target)
                        state.marked = null
                        state.backToList()
                        Toast.makeText(context, "已移至「$target」", Toast.LENGTH_SHORT).show()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Toast.makeText(context, "移动失败，请重新选择题目", Toast.LENGTH_SHORT).show()
                    } finally {
                        busy = false
                    }
                }
            })
    }

    val marked = state.marked
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 48.dp) {
        Column(
            Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp).padding(top = 8.dp)
        ) {
            if (selected != null) {
                QuestionDetail(state, selected, settings.floatingWindow.answerTextSizeSp, onOpenHistory,
                    onMove = { if (!busy) moving = setOf(selected.id) })
                return@Column
            }
            if (marked == null) Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuestionSearchField(state, modifier = Modifier.weight(1f))
                if (onImport != null && !history) Button(
                    onClick = { stopTyping(); onImport() },
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier.height(BankToolbarHeight), shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("导入")
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (marked == null && !overview) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { stopTyping(); state.reset() },
                        contentPadding = PaddingValues(horizontal = 5.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(16.dp))
                        Text("分类")
                    }
                    val title = when {
                        history -> "解题历史"
                        category != null -> category
                        else -> "全部题目"
                    }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (results != null) {
                        Text(if (updating) "匹配中" else "${results.rows.size} 道",
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!history && results != null && results.rows.isNotEmpty()) {
                        TextButton(enabled = !updating && !busy, onClick = {
                            stopTyping()
                            state.marked = emptySet()
                        }) { Text("多选") }
                    }
                }
            }
            if (overview) {
                BankCategories(state.repository, onHistory = { stopTyping(); state.openHistory() }) { name ->
                    stopTyping()
                    state.browse(name)
                }
                return@Column
            }
            if (index?.failed == true) {
                TextButton(onClick = { retry++ }) { Text("题库读取失败，点击重试") }
                return@Column
            }
            if (results == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                return@Column
            }
            if (marked != null) {
                val all = marked.size == results.rows.size && marked.isNotEmpty()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { state.marked = null }, enabled = !busy) { Text("取消") }
                    TextButton(enabled = !updating && !busy, onClick = {
                        state.marked = if (all) emptySet() else results.rows.mapTo(mutableSetOf()) { it.id }
                    }) { Text(if (all) "全不选" else "全选") }
                    Spacer(Modifier.weight(1f))
                    Button(enabled = marked.isNotEmpty() && !busy, onClick = { moving = marked },
                        contentPadding = PaddingValues(horizontal = 14.dp)) { Text("移至分类 (${marked.size})") }
                }
            }
            LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (results.rows.isEmpty() && !updating) item {
                    val message = when {
                        input.isNotBlank() -> "没有匹配的题目，试试其他关键词"
                        history -> "还没有可搜索的历史答案"
                        else -> "这个分类还没有题目"
                    }
                    Column(Modifier.fillMaxWidth().padding(vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(message, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!history && onImport != null && input.isBlank()) {
                            TextButton(onClick = onImport) { Text("导入到此分类") }
                        }
                    }
                }
                items(results.rows, key = { it.id }) { entry ->
                    val checked = marked?.contains(entry.id)
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable(enabled = !updating && !busy) {
                            if (marked != null) {
                                state.marked = if (checked == true) marked - entry.id else marked + entry.id
                            } else {
                                stopTyping()
                                state.selectedId = entry.id
                            }
                        }) {
                        if (checked != null) {
                            Checkbox(checked, onCheckedChange = null)
                            Spacer(Modifier.width(12.dp))
                        }
                        QuestionRow(entry, results.query)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
internal fun QuestionSearchField(
    state: QuestionBrowserState,
    modifier: Modifier = Modifier,
    onActivate: (() -> Unit)? = null,
    active: Boolean = true
) {
    val requester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val inHeader = onActivate != null
    val input = if (inHeader && !active) "" else state.input
    LaunchedEffect(active, state.selectedId) {
        if (!active || state.selectedId != null) {
            focus.clearFocus()
            if (inHeader && active && state.selectedId != null) keyboard?.hide()
        }
    }
    val style = if (inHeader) MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 16.sp)
        else MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = input,
        onValueChange = { state.backToList(); state.input = it },
        modifier = modifier.focusRequester(requester).onFocusChanged {
            if (it.isFocused) onActivate?.invoke()
        },
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); keyboard?.hide() }),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth()
                    .then(if (inHeader) Modifier.fillMaxHeight() else Modifier.height(BankToolbarHeight))
                    .background(MaterialTheme.colorScheme.surfaceContainer,
                        if (inHeader) RoundedCornerShape(50) else RoundedCornerShape(14.dp))
                    .padding(start = if (inHeader) 8.dp else 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val editingHeader = inHeader && input.isNotEmpty()
                if (!editingHeader) Icon(Icons.Default.Search, null, Modifier.size(if (inHeader) 16.dp else 19.dp))
                Box(Modifier.weight(1f).padding(horizontal = if (editingHeader) 2.dp else 5.dp),
                    contentAlignment = Alignment.CenterStart) {
                    if (input.isEmpty()) Text(
                        when {
                            inHeader -> "搜题"
                            active && state.source == QuestionSource.HISTORY -> "搜索历史记录"
                            active && state.category != null -> "搜索当前分类"
                            else -> "搜索题库"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = style, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    field()
                }
                if (input.isNotEmpty()) IconButton(
                    modifier = Modifier.size(if (inHeader) 24.dp else 44.dp),
                    onClick = {
                        state.backToList()
                        state.input = ""
                        requester.requestFocus()
                        keyboard?.show()
                    }
                ) { Icon(Icons.Default.Clear, "清空搜索", Modifier.size(18.dp)) }
            }
        }
    )
}

@Composable
private fun QuestionRow(
    entry: QuestionEntry,
    query: QuestionQuery
) {
    val heading = remember(entry, query) {
        val question = query.preview(entry.question, 120)
        val title = query.preview(entry.title, 120)
        when {
            question.highlights.isNotEmpty() -> question
            title.highlights.isNotEmpty() || entry.question.isBlank() -> title
            else -> question
        }
    }
    val answer = remember(entry, query) { query.preview(entry.answer, 100) }
    val answerOnly = heading.text.isBlank()
    Column(
        Modifier.fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(entry.category ?: entry.source.label,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 88.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh,
                RoundedCornerShape(5.dp)).padding(horizontal = 5.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text((if (answerOnly) answer else heading).annotated(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium, maxLines = if (answerOnly) 3 else 2, overflow = TextOverflow.Ellipsis)
        }
        if (!answerOnly) Text(answer.annotated(), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun QuestionPreview.annotated() = buildAnnotatedString {
    if (ellipsis) append("…")
    val shift = length
    append(text.replace('\n', ' ').replace('\r', ' '))
    highlights.forEach {
        addStyle(SpanStyle(background = MaterialTheme.colorScheme.surfaceContainerHighest,
            color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold), shift + it.first, shift + it.last + 1)
    }
}

@Composable
private fun QuestionDetail(
    state: QuestionBrowserState,
    entry: QuestionEntry,
    answerSize: Int,
    onOpenHistory: ((String) -> Unit)?,
    onMove: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember(entry.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(entry.category ?: if (entry.historyId == null) "导入题目" else "历史记录", modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = { copyToClipboardWithToast(context, "答案", entry.answer, "已复制答案") }) {
            Icon(Icons.Default.ContentCopy, "复制答案", Modifier.size(19.dp))
        }
        if (entry.historyId != null) {
            if (onOpenHistory != null) TextButton(onClick = { onOpenHistory(entry.historyId) }) { Text("查看对话") }
        } else {
            TextButton(onClick = onMove) {
                Icon(Icons.Default.FolderOpen, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("移至分类")
            }
            IconButton(onClick = { confirm = true }) { Icon(Icons.Default.DeleteOutline, "删除导入题目") }
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (entry.title.isNotBlank()) Text(entry.title, style = MaterialTheme.typography.titleMedium)
        if (entry.question.isNotBlank()) Text(entry.question, style = MaterialTheme.typography.bodyMedium)
        if (entry.question.isNotBlank() || entry.title.isNotBlank()) HorizontalDivider()
        Text("答案", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AnswerTextSize(answerSize) { MarkdownLatexText(entry.answer, Modifier.fillMaxWidth()) }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("删除这道题？") },
        text = { Text("只删除这条导入记录，原文件和历史记录都会保留。") },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                scope.launch {
                    try {
                        state.repository.delete(entry.id)
                        state.backToList()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Toast.makeText(context, "删除失败，请重试", Toast.LENGTH_SHORT).show()
                    }
                }
            }) { Text("删除") }
        }
    )
}
