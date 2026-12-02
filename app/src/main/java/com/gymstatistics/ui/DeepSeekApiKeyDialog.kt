package com.gymstatistics.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymstatistics.data.AI_PROVIDER_PRESETS
import com.gymstatistics.data.DEFAULT_AI_ENDPOINT
import com.gymstatistics.data.DEFAULT_AI_MODEL
import com.gymstatistics.data.findAiProviderPreset
import com.gymstatistics.data.normalizeChatCompletionsEndpoint
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeepSeekApiKeyDialog(
    configured: Boolean,
    endpoint: String = DEFAULT_AI_ENDPOINT,
    model: String = DEFAULT_AI_MODEL,
    onSave: (key: String, endpoint: String, model: String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onFetchModels: (suspend (keyInput: String, endpointInput: String) -> Result<List<String>>)? = null,
) {
    var keyInput by remember { mutableStateOf("") }
    var endpointInput by remember(endpoint) { mutableStateOf(endpoint) }
    var modelInput by remember(model) { mutableStateOf(model) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var detectingModels by remember { mutableStateOf(false) }
    var detectedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var modelsError by remember { mutableStateOf<String?>(null) }
    var modelFilter by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val matchedPreset = remember(endpointInput) { findAiProviderPreset(endpointInput) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI 接口设置") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "API Key 仅用于本机调用并使用系统密钥库加密保存。支持下方预设服务商或自定义兼容接口。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "服务商预设",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AI_PROVIDER_PRESETS.forEach { preset ->
                        GymUnitFilterChip(
                            label = preset.label,
                            selected = matchedPreset?.id == preset.id,
                            onClick = {
                                endpointInput = preset.endpoint
                                modelInput = preset.defaultModel
                                validationError = null
                                detectedModels = emptyList()
                                modelsError = null
                                modelFilter = ""
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it; validationError = null; modelsError = null },
                    label = { Text("API Key") },
                    placeholder = {
                        Text(if (configured) "已配置，留空保持不变" else "请输入 API Key")
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = endpointInput,
                    onValueChange = { endpointInput = it; validationError = null; modelsError = null },
                    label = { Text("接口地址（HTTPS）") },
                    placeholder = { Text(DEFAULT_AI_ENDPOINT) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = modelInput,
                    onValueChange = { modelInput = it; validationError = null },
                    label = { Text("模型名称") },
                    placeholder = { Text(matchedPreset?.defaultModel ?: DEFAULT_AI_MODEL) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (onFetchModels != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val normalizedEndpoint = runCatching {
                                normalizeChatCompletionsEndpoint(endpointInput)
                            }.getOrElse { error ->
                                modelsError = error.message ?: "接口地址格式无效"
                                return@OutlinedButton
                            }
                            detectingModels = true
                            modelsError = null
                            scope.launch {
                                val result = onFetchModels(keyInput, normalizedEndpoint)
                                detectingModels = false
                                result
                                    .onSuccess { list ->
                                        detectedModels = list
                                        modelFilter = ""
                                    }
                                    .onFailure { error ->
                                        detectedModels = emptyList()
                                        modelsError = error.message ?: "检测模型列表失败"
                                    }
                            }
                        },
                        enabled = !detectingModels,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (detectingModels) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("正在检测模型列表...")
                        } else {
                            Text("检测模型列表")
                        }
                    }
                    modelsError?.let { errorText ->
                        Spacer(Modifier.height(4.dp))
                        Text(errorText, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                    if (detectedModels.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "检测到 ${detectedModels.size} 个模型（点击填入）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                        if (detectedModels.size > 6) {
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = modelFilter,
                                onValueChange = { modelFilter = it },
                                label = { Text("筛选模型") },
                                singleLine = true,
                                trailingIcon = if (modelFilter.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { modelFilter = "" }) {
                                            Icon(Icons.Rounded.Clear, contentDescription = "清空筛选")
                                        }
                                    }
                                } else {
                                    null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val filteredModels = remember(detectedModels, modelFilter) {
                            val q = modelFilter.trim()
                            if (q.isEmpty()) detectedModels
                            else detectedModels.filter { it.contains(q, ignoreCase = true) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (filteredModels.isEmpty()) {
                                Text(
                                    "没有匹配的模型",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp),
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 180.dp)
                                        .verticalScroll(rememberScrollState()),
                                ) {
                                    filteredModels.forEachIndexed { index, candidate ->
                                        val selected = modelInput.trim().equals(candidate, ignoreCase = true)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    modelInput = candidate
                                                    validationError = null
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                        ) {
                                            Text(
                                                candidate,
                                                fontSize = 13.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (selected) {
                                                Spacer(Modifier.width(6.dp))
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = "当前模型",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        if (index < filteredModels.lastIndex) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (endpointInput.trim() != DEFAULT_AI_ENDPOINT || modelInput.trim() != DEFAULT_AI_MODEL) {
                    TextButton(
                        onClick = {
                            endpointInput = DEFAULT_AI_ENDPOINT
                            modelInput = DEFAULT_AI_MODEL
                            validationError = null
                            detectedModels = emptyList()
                            modelsError = null
                            modelFilter = ""
                        },
                    ) {
                        Text("恢复默认 DeepSeek 配置")
                    }
                }
                validationError?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (!configured && keyInput.isBlank()) {
                        validationError = "API Key 不能为空"
                        return@TextButton
                    }
                    val normalizedEndpoint = runCatching {
                        normalizeChatCompletionsEndpoint(endpointInput)
                    }.getOrElse { error ->
                        validationError = error.message ?: "接口地址格式无效"
                        return@TextButton
                    }
                    onSave(keyInput, normalizedEndpoint, modelInput)
                    onDismiss()
                },
            ) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (configured) {
                    TextButton(onClick = { onDelete(); onDismiss() }) { Text("删除 Key") }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}
