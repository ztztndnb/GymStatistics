package com.gymstatistics.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymstatistics.data.DEFAULT_AI_ENDPOINT
import com.gymstatistics.data.DEFAULT_AI_MODEL
import com.gymstatistics.data.normalizeChatCompletionsEndpoint

@Composable
internal fun DeepSeekApiKeyDialog(
    configured: Boolean,
    endpoint: String = DEFAULT_AI_ENDPOINT,
    model: String = DEFAULT_AI_MODEL,
    onSave: (key: String, endpoint: String, model: String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var keyInput by remember { mutableStateOf("") }
    var endpointInput by remember(endpoint) { mutableStateOf(endpoint) }
    var modelInput by remember(model) { mutableStateOf(model) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI 接口设置") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "API Key 仅用于本机调用并使用系统密钥库加密保存。支持 DeepSeek 或其他兼容 OpenAI 的多模态接口。",
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it; validationError = null },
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
                    onValueChange = { endpointInput = it; validationError = null },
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
                    placeholder = { Text(DEFAULT_AI_MODEL) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (endpointInput.trim() != DEFAULT_AI_ENDPOINT || modelInput.trim() != DEFAULT_AI_MODEL) {
                    TextButton(
                        onClick = {
                            endpointInput = DEFAULT_AI_ENDPOINT
                            modelInput = DEFAULT_AI_MODEL
                            validationError = null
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
