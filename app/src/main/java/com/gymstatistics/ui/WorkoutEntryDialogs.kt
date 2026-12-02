package com.gymstatistics.ui

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.PopupProperties
import com.gymstatistics.GymViewModel
import com.gymstatistics.data.AppJson
import com.gymstatistics.data.ExerciseRecord
import com.gymstatistics.data.MuscleSelection
import com.gymstatistics.data.PlannedExercise
import com.gymstatistics.data.SessionRecord
import com.gymstatistics.data.buildActions
import com.gymstatistics.data.completedPlanExerciseIds
import com.gymstatistics.data.latestExerciseForName
import com.gymstatistics.data.planDayIndex
import kotlinx.serialization.builtins.ListSerializer
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

/** "60kg，10 × 3组" (or "60kg，10个" when 组数<=1). */
internal fun exerciseLine(ex: ExerciseRecord): String {
    val data = buildString {
        ex.data?.let { append(fmtNum(it)) }
        append(ex.unit)
    }
    val parts = mutableListOf<String>()
    if (data.isNotBlank()) parts += data
    val count = ex.count
    val sets = ex.sets
    if (count != null) {
        parts += if (sets == null || sets <= 1) "${count}个" else "${count} × ${sets}组"
    }
    return parts.joinToString("，")
}

internal fun exerciseLine(ex: PlannedExercise): String = exerciseLine(
    ExerciseRecord(
        name = ex.name,
        data = ex.data,
        unit = ex.unit,
        count = ex.count,
        sets = ex.sets,
        note = ex.note,
        muscles = ex.muscles,
    )
)

internal fun fmtNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()

private class ExerciseDraft(initial: ExerciseRecord? = null, defaultUnit: String = "kg") {
    var name by mutableStateOf(initial?.name ?: "")
    var data by mutableStateOf(initial?.data?.let { fmtNum(it) } ?: "")
    var unit by mutableStateOf(initial?.unit ?: defaultUnit)
    var count by mutableStateOf(initial?.count?.toString() ?: "")
    var sets by mutableStateOf(initial?.sets?.toString() ?: "")
    var muscles by mutableStateOf(initial?.muscles ?: emptyList())
}

@Composable
internal fun WorkoutEntryDialog(
    viewModel: GymViewModel,
    defaultDate: LocalDate,
    initial: ExerciseRecord? = null,
    editingExerciseId: String? = null,
    showDateShortcut: Boolean = false,
    onSaved: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val workoutData = viewModel.workoutData
    val loaded = viewModel.loaded
    var recordDate by remember(defaultDate) { mutableStateOf(defaultDate) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var pendingAssociation by remember { mutableStateOf<Pair<ExerciseRecord, String>?>(null) }
    fun finishSaved(exercise: ExerciseRecord) {
        onSaved(exercise.name)
        onDismiss()
    }
    val association = pendingAssociation
    if (association != null) {
        AlertDialog(
            onDismissRequest = { finishSaved(association.first) },
            title = { Text("关联训练计划") },
            text = { Text("检测到同名的计划动作，是否将本次手动记录关联到计划？") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.associateExerciseWithPlan(recordDate.toString(), association.first.id, association.second)
                    finishSaved(association.first)
                }) { Text("关联") }
            },
            dismissButton = { TextButton(onClick = { finishSaved(association.first) }) { Text("暂不关联") } },
        )
        return
    }

    AddSessionDialog(
        defaultDate = recordDate,
        initial = initial,
        initialNote = initial?.note ?: "",
        defaultUnit = viewModel.lastWorkoutUnit,
        isEditing = editingExerciseId != null,
        sessions = workoutData.sessions,
        confirmEnabled = loaded && !saving,
        saveError = saveError,
        onRecordToday = if (showDateShortcut) ({ recordDate = LocalDate.now() }) else null,
        onDismiss = { if (!saving) onDismiss() },
        onConfirm = { date, note, exercise ->
            if (editingExerciseId != null) {
                viewModel.updateExercise(date, editingExerciseId, exercise, note)
                onDismiss()
            } else if (!saving) {
                val planDay = workoutData.trainingPlan?.days?.firstOrNull { it.weekday == planDayIndex(recordDate) }
                val completed = completedPlanExerciseIds(workoutData.sessions.firstOrNull { it.date == date })
                val matchingPlan = planDay?.exercises?.firstOrNull {
                    it.name == exercise.name && it.id !in completed && exercise.plannedExerciseId == null
                }
                saving = true
                saveError = null
                viewModel.addExercise(date, note, exercise) { error ->
                    saving = false
                    if (error != null) saveError = error.message ?: "保存失败，请重试"
                    else if (matchingPlan != null) pendingAssociation = exercise to matchingPlan.id
                    else finishSaved(exercise)
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSessionDialog(
    defaultDate: LocalDate,
    initial: ExerciseRecord?,
    initialNote: String,
    defaultUnit: String,
    isEditing: Boolean,
    sessions: List<SessionRecord>,
    confirmEnabled: Boolean,
    saveError: String?,
    onRecordToday: (() -> Unit)?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, ExerciseRecord) -> Unit,
) {
    var note by remember(initialNote) { mutableStateOf(initialNote) }
    var showMuscleDemo by remember { mutableStateOf(false) }
    var exercise by remember(initial?.id, defaultUnit) { mutableStateOf(ExerciseDraft(initial, defaultUnit)) }
    val actionNames = if (isEditing) emptyList() else remember(sessions) { buildActions(sessions).map { it.name } }
    val fieldColors = gymInputFieldColors()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(.9f)
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isEditing) "编辑动作" else "记录训练",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val isToday = defaultDate == LocalDate.now()
                    if (!isEditing && (onRecordToday != null || !isToday)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            Text(
                                if (isToday) "记录日期为 $defaultDate（今天）" else "记录日期为 $defaultDate（非今天）",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isToday) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.tertiary,
                            )
                            if (!isToday && onRecordToday != null) {
                                TextButton(onClick = onRecordToday, enabled = confirmEnabled) { Text("记到今天") }
                            }
                        }
                    }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
            ) {
                ExerciseEditor(
                    draft = exercise,
                    actionNames = actionNames,
                    onPickAction = { name ->
                        val latest = latestExerciseForName(sessions, name)
                        if (latest != null) {
                            exercise = ExerciseDraft(latest, defaultUnit)
                            note = latest.note
                        } else {
                            exercise.name = name
                        }
                    },
                    onChooseMuscles = { showMuscleDemo = true },
                )
                Spacer(Modifier.height(10.dp))
                TextField(
                    value = note,
                    onValueChange = { note = it },
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("备注(可选)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (saveError != null) {
                    Text(saveError, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Button(
                enabled = confirmEnabled,
                onClick = {
                    val rec = ExerciseRecord(
                        name = exercise.name.trim(),
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        note = note.trim(),
                        data = exercise.data.trim().toDoubleOrNull(),
                        unit = exercise.unit.trim(),
                        count = exercise.count.trim().toIntOrNull(),
                        sets = exercise.sets.trim().toIntOrNull(),
                        muscles = exercise.muscles,
                    )
                    onConfirm(defaultDate.toString(), note, rec)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("保存") }
        }
    }

    if (showMuscleDemo) {
        MusclePickerDemo(
            initialMuscles = exercise.muscles,
            onSelectionChanged = { exercise.muscles = it },
            onDismiss = { showMuscleDemo = false },
        )
    }
}

@Composable
private fun ExerciseEditor(
    draft: ExerciseDraft,
    actionNames: List<String>,
    onPickAction: (String) -> Unit,
    onChooseMuscles: () -> Unit,
) {
    var nameFocused by remember { mutableStateOf(false) }
    var showSuggestions by remember { mutableStateOf(false) }
    val matches = remember(actionNames, draft.name, nameFocused) {
        if (!nameFocused || normalizeSearchText(draft.name).isEmpty()) emptyList()
        else actionNames.asSequence().filter { actionMatchesQuery(it, draft.name) }.take(3).toList()
    }
    val expanded = showSuggestions && matches.isNotEmpty()
    val fieldColors = gymInputFieldColors()

    Column(modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            TextField(
                value = draft.name,
                onValueChange = { draft.name = it; showSuggestions = true },
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                label = { Text("动作名称") },
                singleLine = true,
                trailingIcon = if (draft.name.isNotEmpty()) {
                    {
                        IconButton(onClick = { draft.name = ""; showSuggestions = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清空动作名称", modifier = Modifier.size(18.dp))
                        }
                    }
                } else null,
                modifier = Modifier.fillMaxWidth().testTag("record-action-name")
                    .onFocusChanged {
                        nameFocused = it.isFocused
                        showSuggestions = it.isFocused
                    },
            )
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { showSuggestions = false },
                modifier = Modifier.width(maxWidth),
                properties = PopupProperties(focusable = false),
            ) {
                matches.forEach { name ->
                    DropdownMenuItem(text = { Text(name) }, onClick = {
                        onPickAction(name)
                        showSuggestions = false
                    })
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            TextField(
                value = draft.data,
                onValueChange = { draft.data = it },
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                label = { Text("数据") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            TextField(
                value = draft.unit,
                onValueChange = { draft.unit = it },
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                label = { Text("单位") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        val currentUnit = draft.unit.trim()
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 6.dp),
        ) {
            GymUnitFilterChip("无单位", currentUnit.isEmpty()) { draft.unit = "" }
            GymUnitFilterChip("kg", currentUnit.equals("kg", ignoreCase = true)) { draft.unit = "kg" }
            GymUnitFilterChip("磅", currentUnit == "磅") { draft.unit = "磅" }
            GymUnitFilterChip("lbs", currentUnit.equals("lbs", ignoreCase = true)) { draft.unit = "lbs" }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            TextField(
                value = draft.count,
                onValueChange = { draft.count = it },
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                label = { Text("个数(每组)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            TextField(
                value = draft.sets,
                onValueChange = { draft.sets = it },
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                label = { Text("组数") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        Spacer(Modifier.height(6.dp))
        if (draft.muscles.isNotEmpty()) {
            Text(
                "已选择肌肉：${draft.muscles.joinToString("、") { it.name }}",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
        TextButton(onClick = onChooseMuscles, modifier = Modifier.fillMaxWidth()) { Text("选择锻炼肌群") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusclePickerDemo(
    initialMuscles: List<MuscleSelection>,
    onSelectionChanged: (List<MuscleSelection>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var pendingSelection by remember { mutableStateOf(initialMuscles) }
    val palette = MaterialTheme.colorScheme
    fun css(color: Color) = "#%06X".format(color.toArgb() and 0xffffff)
    val pickerColors = JSONObject().apply {
        put("background", css(palette.surface))
        put("surface", css(palette.surfaceContainerHigh))
        put("text", css(palette.onSurface))
        put("muted", css(palette.onSurfaceVariant))
        put("primary", css(palette.primary))
        put("onPrimary", css(palette.onPrimary))
        put("border", css(palette.outlineVariant))
        put("fill", css(lerp(palette.surface, palette.onSurfaceVariant, .55f)))
    }.toString()
    val initialJson = remember(initialMuscles) {
        AppJson.json.encodeToString(ListSerializer(MuscleSelection.serializer()), initialMuscles)
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("选择锻炼肌群") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        TextButton(onClick = {
                            onSelectionChanged(pendingSelection)
                            onDismiss()
                        }) { Text("完成") }
                    },
                )
            },
        ) { padding ->
            AndroidView(
                factory = {
                    WebView(context).apply {
                        setBackgroundColor(palette.surface.toArgb())
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.apply {
                            javaScriptEnabled = true
                            setSupportZoom(false)
                            builtInZoomControls = false
                            displayZoomControls = false
                        }
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun onSelectionChanged(json: String) {
                                mainHandler.post {
                                    runCatching {
                                        AppJson.json.decodeFromString<List<MuscleSelection>>(json)
                                    }.onSuccess { pendingSelection = it }
                                }
                            }
                        }, "AndroidMusclePicker")
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String) {
                                view.evaluateJavascript("setPickerColors($pickerColors);setSelectedMuscles($initialJson)", null)
                            }
                        }
                        loadUrl("file:///android_asset/muscle-picker/index.html")
                    }
                },
                onRelease = { it.removeJavascriptInterface("AndroidMusclePicker"); it.destroy() },
                modifier = Modifier.padding(padding).fillMaxSize(),
            )
        }
    }
}
