package `fun`.kirari.hanako.feature.bank

import android.content.ClipboardManager
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import `fun`.kirari.hanako.core.ui.components.SettingsGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun ContentResolver.categoryFor(uri: Uri): String = runCatching {
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }?.substringBeforeLast('.')?.trim()?.takeIf(String::isNotBlank)
}.getOrNull() ?: UNCLASSIFIED

// Large drafts belong to this navigation entry, never to an Android saved-state Bundle.
internal class QuestionImportModel(initialCategory: String?) : ViewModel() {
    var draft by mutableStateOf("")
    var chosenCategory by mutableStateOf(initialCategory)
    private var suggestedCategory by mutableStateOf(UNCLASSIFIED)
    val category get() = chosenCategory ?: suggestedCategory
    var preview by mutableStateOf<ImportPreview?>(null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var receipt by mutableStateOf<String?>(null)

    private fun runImportStep(failure: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                error = e.message ?: failure
            } catch (_: Exception) {
                error = failure
            } finally {
                busy = false
            }
        }
    }

    fun prepare(resolver: ContentResolver, uri: Uri? = null) = runImportStep("读取失败，请重新选择 TXT 文件") {
        val (text, name) = if (uri == null) draft to "粘贴导入" else withContext(Dispatchers.IO) {
            val contents = requireNotNull(resolver.openInputStream(uri)) { "无法打开文件" }.use(::readQuestionText)
            contents to resolver.categoryFor(uri)
        }
        val parsed = withContext(Dispatchers.Default) { parseQuestions(text) }
        require(parsed.items.isNotEmpty()) {
            "没有找到完整的题目和答案，请检查文本" + parsed.invalidLines.lineHint()
        }
        suggestedCategory = name
        preview = parsed
    }

    fun save(repository: QuestionBankRepository) = runImportStep("保存失败，请检查剩余空间后重试") {
        val parsed = preview ?: return@runImportStep
        val (added, classified) = repository.insert(parsed.items, category)
        val repeated = parsed.duplicates + parsed.items.size - added - classified
        val moved = if (classified > 0) "，旧题归类 $classified 道" else ""
        receipt = "已导入 $added 道$moved，重复 $repeated 道，跳过 ${parsed.invalid} 道"
    }
}

private fun List<Int>.lineHint() = if (isEmpty()) "" else
    "（第" + take(6).joinToString("、") + (if (size > 6) "等行" else "行") + "）"

@Composable
internal fun QuestionImportScreen(repository: QuestionBankRepository, initialCategory: String?, onImported: () -> Unit) {
    val model = viewModel { QuestionImportModel(initialCategory) }
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && uri.scheme == ContentResolver.SCHEME_CONTENT) model.prepare(context.contentResolver, uri)
    }
    val preview = model.preview
    var pickingCategory by remember { mutableStateOf(false) }
    var creatingCategory by remember { mutableStateOf(false) }
    val destination = if (preview == null) model.chosenCategory else model.category
    if (pickingCategory) {
        CategoryPicker(repository, "选择导入分类", destination,
            onDismiss = { pickingCategory = false },
            onChoose = { model.chosenCategory = it; pickingCategory = false })
    }
    if (creatingCategory) {
        CategoryNameDialog(repository, onDismiss = { creatingCategory = false },
            onSaved = { model.chosenCategory = it; creatingCategory = false })
    }
    LaunchedEffect(model.receipt) {
        model.receipt?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            onImported()
        }
    }
    BackHandler(enabled = preview != null && !model.busy) { model.preview = null }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        model.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(modifier = Modifier.weight(1f), enabled = !model.busy,
                shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                onClick = { focus.clearFocus(); pickingCategory = true }) {
                Icon(Icons.Default.FolderOpen, null, Modifier.size(20.dp))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text("导入到", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(destination ?: "选择分类", style = MaterialTheme.typography.titleSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Default.ArrowDropDown, "选择导入分类", Modifier.size(20.dp))
            }
            TextButton(enabled = !model.busy, onClick = { focus.clearFocus(); creatingCategory = true }) {
                Text("新建分类")
            }
        }
        if (preview == null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (destination == null) Text("未选择时，TXT 按文件名分类，粘贴的题目归入「粘贴导入」。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = {
                    focus.clearFocus()
                    picker.launch(arrayOf("text/plain", "text/*", "application/octet-stream"))
                }, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) { Text("选择 TXT 文件") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("或粘贴题目和答案", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(enabled = !model.busy, onClick = {
                        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                        if (text.isNullOrBlank()) model.error = "剪贴板里没有文本"
                        else {
                            model.draft = listOf(model.draft, text).filter { it.isNotBlank() }.joinToString("\n\n")
                            model.error = null
                        }
                    }) { Text(if (model.draft.isEmpty()) "粘贴" else "追加粘贴") }
                }
                OutlinedTextField(
                    value = model.draft,
                    onValueChange = { model.draft = it; model.error = null },
                    placeholder = { Text("题目：…\n答案：…") },
                    enabled = !model.busy, modifier = Modifier.fillMaxWidth(), minLines = 5, maxLines = 9
                )
                SettingsGroup {
                    Text("导入格式", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Text("每题之间空一行。选项写在题目下方，解析写在答案下方。也可以从表格复制题目、答案两列。单个文件最多 4 MB。",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Button(onClick = {
                focus.clearFocus()
                model.prepare(context.contentResolver)
            }, enabled = !model.busy && model.draft.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("预览粘贴内容") }
        } else {
            Text("识别到 ${preview.items.size} 道题", style = MaterialTheme.typography.titleMedium)
            Text("「未分类」中相同的题目和答案会归入此类，其他分类的重复题会跳过。\n文本内重复 ${preview.duplicates} 道，格式不完整或过长 ${preview.invalid} 道${preview.invalidLines.lineHint()}。" +
                if (preview.ambiguousLines.isEmpty()) "" else "\n编号按答案步骤保留${preview.ambiguousLines.lineHint()}，请核对分题位置。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(preview.items) { item ->
                    SettingsGroup {
                        Text(item.question, style = MaterialTheme.typography.titleSmall, maxLines = 5, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(6.dp))
                        Text(item.answer, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), enabled = !model.busy,
                    onClick = { model.preview = null; model.error = null }) { Text("返回修改") }
                Button(modifier = Modifier.weight(1f), enabled = !model.busy,
                    onClick = { focus.clearFocus(); model.save(repository) }) { Text("确认导入") }
            }
        }
    }
}
