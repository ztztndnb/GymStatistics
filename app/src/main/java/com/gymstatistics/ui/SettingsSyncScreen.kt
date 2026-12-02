package com.gymstatistics.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymstatistics.GymViewModel
import com.gymstatistics.data.AppJson
import com.gymstatistics.data.BodyData
import com.gymstatistics.data.ImportMode
import com.gymstatistics.data.SessionRecord
import com.gymstatistics.data.TrainingPlan
import com.gymstatistics.data.WorkoutData
import com.gymstatistics.data.WorkoutMode
import com.gymstatistics.data.validateBodyData
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsPage(
    viewModel: GymViewModel,
    snackbarHostState: SnackbarHostState,
    selectedWorkoutMode: WorkoutMode,
    onWorkoutModeChange: (WorkoutMode) -> Unit,
    onBack: () -> Unit,
    onSync: () -> Unit,
) {
    val foodState = viewModel.foodState
    val keyConfigured = foodState.deepSeekKeyConfigured
    var showKeyDialog by remember { mutableStateOf(false) }

    BackHandler { onBack() }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("设置", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            Text("训练模式", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            WorkoutModeSwitch(
                selected = selectedWorkoutMode,
                onSelected = onWorkoutModeChange,
                horizontalPadding = 0.dp,
            )
            Spacer(Modifier.height(24.dp))
            Text("AI 食物分析", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("AI 接口与模型", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (keyConfigured) "已配置 · 模型：${foodState.aiModel}" else "尚未配置 API Key · 默认模型：${foodState.aiModel}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { showKeyDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (keyConfigured) "修改 AI 配置" else "配置 API Key")
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("数据与同步", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onSync, modifier = Modifier.fillMaxWidth()) { Text("局域网同步") }
        }
    }

    if (showKeyDialog) {
        DeepSeekApiKeyDialog(
            configured = keyConfigured,
            endpoint = foodState.aiEndpoint,
            model = foodState.aiModel,
            onSave = viewModel::saveAiSettings,
            onDelete = viewModel::clearDeepSeekApiKey,
            onDismiss = { showKeyDialog = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SyncPage(viewModel: GymViewModel, onBack: () -> Unit) {
    val syncState = viewModel.syncState
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(syncState.syncUrl) { copied = false }

    // import flow state
    var pendingImport by remember { mutableStateOf<ImportBundle?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importMode by remember { mutableStateOf<ImportMode>(ImportMode.ALL) }
    var importDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var showDupDialog by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    val importScope = rememberCoroutineScope()
    fun startImport(overwrite: Boolean) {
        val bundle = pendingImport ?: return
        val mode = if (importMode is ImportMode.ALL) ImportMode.ALL else ImportMode.DATE(importDate)
        importing = true
        importError = null
        importScope.launch {
            try {
                viewModel.importBackup(bundle.sessions, mode, overwrite, if (mode is ImportMode.ALL) bundle.trainingPlan else null, bundle.bodyData)
                showImportDialog = false; showDupDialog = false; pendingImport = null
            } catch (e: Exception) {
                importError = e.message ?: "导入失败，请检查文件后重试"
            } finally { importing = false }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val json = try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes().toString(Charsets.UTF_8).removePrefix("\uFEFF")
                } ?: ""
            } catch (e: Exception) { "" }
            try {
                val parsed = parseImportData(json)
                require(parsed.sessions.isNotEmpty() || parsed.trainingPlan != null || parsed.bodyData != null) { "文件中没有可导入的数据" }
                pendingImport = parsed
                importMode = ImportMode.ALL
                importDate = LocalDate.now().toString()
                importError = null
                showImportDialog = true
            } catch (e: Exception) { importError = e.message ?: "无法读取导入文件" }
        }
    }

    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("局域网同步", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("局域网同步", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Switch(checked = syncState.syncEnabled, onCheckedChange = { viewModel.setSync(it) })
                    }
                    Text(
                        if (syncState.syncEnabled) "开启中" else "已关闭",
                        fontSize = 12.sp,
                        color = if (syncState.syncEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            val url = syncState.syncUrl
            val token = syncState.syncToken
            if (syncState.syncEnabled && url != null) {
                Text("电脑浏览器访问(同一 WiFi/局域网):", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.height(6.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            url,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                        if (!token.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "本次配对码：$token",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(url))
                        copied = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (copied) "已复制链接" else "复制链接")
                }
            } else {
                Text(
                    "开启后,同一局域网内的电脑可在浏览器查看并导出训练数据",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "需与手机处于同一 WiFi/局域网",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }

            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = { filePicker.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text("从文件导入数据")
            }
            importError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    if (showImportDialog) {
        ImportDialog(
            sessions = pendingImport?.sessions ?: emptyList(),
            bodyData = pendingImport?.bodyData,
            error = importError,
            busy = importing,
            mode = importMode,
            onModeChange = { importMode = it },
            date = importDate,
            onDateChange = { importDate = it },
            onDismiss = { if (!importing) { showImportDialog = false; pendingImport = null } },
            onImport = {
                val mode = if (importMode is ImportMode.ALL) ImportMode.ALL else ImportMode.DATE(importDate)
                val dup = viewModel.importPreview(pendingImport?.sessions ?: emptyList(), mode, pendingImport?.bodyData)
                if (dup > 0) { showImportDialog = false; showDupDialog = true }
                else startImport(false)
            },
        )
    }

    if (showDupDialog) {
        AlertDialog(
            onDismissRequest = { if (!importing) { showDupDialog = false; pendingImport = null } },
            title = { Text("检测到重复") },
            text = { Column { Text("已有日期：训练记录可合并，身体数据可覆盖当天整份记录。也可跳过重复。"); importError?.let { Text(it, color = MaterialTheme.colorScheme.error) } } },
            confirmButton = {
                TextButton(enabled = !importing, onClick = { startImport(true) }) { Text("合并/覆盖") }
            },
            dismissButton = {
                TextButton(enabled = !importing, onClick = { startImport(false) }) { Text("跳过重复") }
            },
        )
    }
}

@Composable
private fun ImportDialog(
    sessions: List<SessionRecord>,
    bodyData: BodyData?,
    error: String?,
    busy: Boolean,
    mode: ImportMode,
    onModeChange: (ImportMode) -> Unit,
    date: String,
    onDateChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onImport: () -> Unit,
) {
    val dates = (sessions.map { it.date } + bodyData?.records.orEmpty().map { it.date }).distinct()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入数据") },
        text = {
            Column {
                Text("文件含 ${dates.size} 个日期 / ${sessions.size} 条训练记录 / ${bodyData?.records?.size ?: 0} 天身体数据", fontSize = 13.sp, color = MaterialTheme.colorScheme.outline)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(enabled = !busy, onClick = { onModeChange(ImportMode.ALL) }, modifier = Modifier.weight(1f)) {
                        Text("全部导入", fontWeight = if (mode is ImportMode.ALL) FontWeight.Bold else FontWeight.Normal)
                    }
                    OutlinedButton(enabled = !busy, onClick = { onModeChange(ImportMode.DATE(date)) }, modifier = Modifier.weight(1f)) {
                        Text("按日期导入", fontWeight = if (mode is ImportMode.DATE) FontWeight.Bold else FontWeight.Normal)
                    }
                }
                if (mode is ImportMode.DATE) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = date,
                        enabled = !busy,
                        onValueChange = onDateChange,
                        label = { Text("导入日期 (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                onModeChange(if (mode is ImportMode.ALL) ImportMode.ALL else ImportMode.DATE(date))
                onImport()
            }) { Text("开始导入") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("取消") } },
    )
}

private data class ImportBundle(
    val sessions: List<SessionRecord> = emptyList(),
    val trainingPlan: TrainingPlan? = null,
    val bodyData: BodyData? = null,
)

/** Parse an exported JSON (WorkoutData or SyncPayload) into sessions and an optional plan. */
private fun parseImportData(json: String): ImportBundle {
    require(json.isNotBlank()) { "文件为空或无法读取" }
    val data = AppJson.json.decodeFromString(WorkoutData.serializer(), json)
    data.bodyData?.let(::validateBodyData)
    return ImportBundle(data.sessions, data.trainingPlan, data.bodyData)
}
