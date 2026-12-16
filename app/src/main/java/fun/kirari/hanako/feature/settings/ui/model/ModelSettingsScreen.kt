package `fun`.kirari.hanako.feature.settings.ui.model

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `fun`.kirari.hanako.core.data.*
import `fun`.kirari.hanako.core.ui.components.ReasoningEffortControl
import `fun`.kirari.hanako.core.ui.components.SettingsGroup
import `fun`.kirari.llm.core.ReasoningEffort

@Composable
fun ModelSettingsScreen(
    settings: AppSettings,
    onPickModel: (ModelPurpose) -> Unit,
    onClearModel: (ModelPurpose) -> Unit,
    onPickBackup: (ModelPurpose) -> Unit,
    onClearBackup: (ModelPurpose) -> Unit,
    onReasoningEffortChange: (ReasoningEffort) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("主模型在输出前失败、超时或返回空内容时，自动尝试一次备用模型。备用服务会收到同一请求，可能包含截图和对话，并可能单独计费。",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        listOf(ModelPurpose.VISION, ModelPurpose.TEXT, ModelPurpose.OCR).forEach { purpose ->
            item(key = purpose.name) {
                SettingsGroup {
                    ModelPurposeItem(settings, purpose, { onPickModel(purpose) }, { onClearModel(purpose) })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    BackupModelRow(settings, purpose, { onPickBackup(purpose) }, { onClearBackup(purpose) })
                }
            }
        }
        item {
            SettingsGroup {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("模型思考强度", style = MaterialTheme.typography.titleSmall)
                ReasoningEffortControl(settings = settings, onChange = onReasoningEffortChange)
                Text("应用于当前解题方式的回答、重试和追问。自动沿用服务默认值；较高强度可能增加等待时间和用量。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            }
        }
    }
}

@Composable
private fun BackupModelRow(settings: AppSettings, purpose: ModelPurpose, onPick: () -> Unit, onClear: () -> Unit) {
    val backup = settings.backupFor(purpose)
    val primary = settings.modelSelectionFor(purpose)
    val local = backup?.isLocalOcrSelection() == true
    val name = if (local) settings.localOcr.displayName else backup?.model
    val provider = if (local) "本地设备" else settings.providers.firstOrNull { it.id == backup?.providerId }?.name
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(onClick = onPick).padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("备用模型", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(name ?: "未设置 · 点击选择", style = MaterialTheme.typography.bodyMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (backup != null) {
                Text(when {
                    primary.providerId == null -> "$provider · 选择主模型后生效"
                    primary.isLocalOcrSelection() -> "$provider · 本地识别失败时会发送截图"
                    else -> provider.orEmpty()
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (backup != null) TextButton(onClick = onClear) { Text("移除") }
        IconButton(onClick = onPick) {
            Icon(Icons.Default.ChevronRight, contentDescription = "选择${purpose.displayName}备用模型",
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ModelPurposeItem(settings: AppSettings, purpose: ModelPurpose, onPick: () -> Unit, onClear: () -> Unit) {
    val provider = settings.resolveModelProvider(purpose)
    val model = settings.resolveModelName(purpose)
    val isLocal = purpose == ModelPurpose.OCR && settings.ocrModelSelection.isLocalOcrSelection()
    val hasSelection = isLocal || (provider != null && model.isNotBlank())
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${purpose.displayName}模型", style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onClear, enabled = hasSelection) { Text("留空") }
        }
        Text(when (purpose) {
            ModelPurpose.VISION -> "直接看图并回答，不依赖下面两个模型"
            ModelPurpose.TEXT -> "根据 OCR 识别的文字生成答案"
            ModelPurpose.OCR -> "只负责识字，也可选择本地 OCR"
        }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().clickable(onClick = onPick).padding(vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (hasSelection) model else "未选择 · 点击设置", maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                if (hasSelection) Text(if (isLocal) "本地设备" else provider?.name.orEmpty(),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = "选择${purpose.displayName}模型",
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}
