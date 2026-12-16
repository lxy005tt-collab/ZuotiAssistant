package `fun`.kirari.hanako.feature.bank

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@Composable
internal fun BankCategories(
    repository: QuestionBankRepository,
    onHistory: () -> Unit,
    onBrowse: (String?) -> Unit
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BankCategory?>(null) }
    var deleting by remember { mutableStateOf<BankCategory?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    val categories by produceState<List<BankCategory>?>(null, repository, retry) {
        repository.categories.catch { failed = true }.collect { value = it }
    }
    val groups = categories.orEmpty()
    if (creating || editing != null) {
        CategoryNameDialog(repository, editing?.name,
            onDismiss = { creating = false; editing = null },
            onSaved = { creating = false; editing = null })
    }
    deleting?.let { group ->
        DeleteCategoryDialog(repository, group, onDismiss = { deleting = null })
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("我的分类", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onHistory) { Text("查历史") }
            TextButton(onClick = { creating = true }) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                Text("新建分类")
            }
        }
        when {
            failed -> TextButton(onClick = { failed = false; retry++ }) { Text("分类读取失败，点此重试") }
            categories == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            groups.isEmpty() -> Column(Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.FolderOpen, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("题库为空", style = MaterialTheme.typography.titleSmall)
                Text("可以先建分类，也可以直接导入题目",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        onClick = { onBrowse(null) }
                    ) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.AutoMirrored.Filled.LibraryBooks, null, Modifier.size(20.dp))
                            Text("全部题目", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            Text("${groups.sumOf { it.count }} 道", style = MaterialTheme.typography.bodySmall)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
                        }
                    }
                }
                items(groups, key = { it.name }) { group ->
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).heightIn(min = 60.dp)
                                .clickable { onBrowse(group.name) }.padding(start = 12.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.FolderOpen, null, Modifier.size(20.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(group.name, style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("${group.count} 道题", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { editing = group }) {
                                Icon(Icons.Default.Edit, "重命名分类「${group.name}」", Modifier.size(19.dp))
                            }
                            IconButton(onClick = { deleting = group }) {
                                Icon(Icons.Default.DeleteOutline, "删除分类「${group.name}」", Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CategoryNameDialog(
    repository: QuestionBankRepository,
    previous: String? = null,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit
) {
    var input by remember(previous) { mutableStateOf(previous.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(if (previous == null) "新建分类" else "重命名分类") },
        text = {
            OutlinedTextField(input, { input = it; error = null }, enabled = !saving,
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("分类名称") },
                isError = error != null, supportingText = { error?.let { Text(it) } })
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("取消") } },
        confirmButton = {
            TextButton(enabled = !saving && input.isNotBlank() && input.trim() != previous, onClick = {
                saving = true
                scope.launch {
                    try {
                        repository.saveCategory(previous, input)
                        onSaved(input.trim())
                    } catch (error: CancellationException) {
                        throw error
                    } catch (e: IllegalArgumentException) {
                        error = e.message
                    } catch (_: Exception) {
                        error = "保存失败，请重试"
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (previous == null) "创建" else "保存") }
        }
    )
}

@Composable
internal fun CategoryPicker(
    repository: QuestionBankRepository,
    title: String,
    current: String?,
    onDismiss: () -> Unit,
    onChoose: (String) -> Unit
) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        CategoryNameDialog(repository, onDismiss = { creating = false }, onSaved = onChoose)
        return
    }
    var failed by remember { mutableStateOf(false) }
    val groups by produceState<List<BankCategory>>(emptyList(), repository) {
        repository.categories.catch { failed = true }.collect { value = it }
    }
    val names = remember(groups, current) { (groups.map { it.name } + listOfNotNull(current, UNCLASSIFIED)).distinct() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                TextButton(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                    Text("新建分类")
                }
                if (failed) Text("分类读取失败，请重新打开", color = MaterialTheme.colorScheme.error)
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(names, key = { it }) { name ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(current == name, role = Role.RadioButton) { onChoose(name) },
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = current == name, onClick = null)
                            Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun DeleteCategoryDialog(repository: QuestionBankRepository, group: BankCategory, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("删除分类？") },
        text = {
            Text(if (group.count == 0) "将删除空分类「${group.name}」。"
                else "将永久删除「${group.name}」及其中全部 ${group.count} 道题。其他分类、历史记录和原文件都会保留。")
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("取消") } },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        repository.deleteCategory(group.name, group.count)
                        Toast.makeText(context, "分类已删除", Toast.LENGTH_SHORT).show()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Toast.makeText(context, "未能删除，请核对分类后重试", Toast.LENGTH_LONG).show()
                    } finally {
                        busy = false
                        onDismiss()
                    }
                }
            }) { Text(if (group.count > 0) "删除 ${group.count} 道题" else "删除分类", color = MaterialTheme.colorScheme.error) }
        }
    )
}
