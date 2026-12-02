package com.gymstatistics.ui

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymstatistics.data.FoodAnalysisCalculator
import com.gymstatistics.data.FoodAnalysisItem
import com.gymstatistics.data.FoodAnalysisRecord
import com.gymstatistics.data.NutritionPer100g
import com.gymstatistics.data.replaceFoodAnalysisItem
import java.io.File
import java.util.Locale

private data class FoodReportNutrient(val label: String, val value: Double, val unit: String)

private fun reportNutrients(nutrition: NutritionPer100g): List<FoodReportNutrient> = listOfNotNull(
    nutrition.fiberG?.let { FoodReportNutrient("膳食纤维", it, "g") },
    nutrition.sugarsG?.let { FoodReportNutrient("糖", it, "g") },
    nutrition.sodiumMg?.let { FoodReportNutrient("钠", it, "mg") },
    nutrition.cholesterolMg?.let { FoodReportNutrient("胆固醇", it, "mg") },
)

internal fun historyImageFile(context: Context, record: FoodAnalysisRecord): File? = record.imageFileName
    .takeIf(String::isNotBlank)
    ?.let { File(context.filesDir, "food-analysis-images/$it") }
    ?.takeIf(File::exists)

@Composable
internal fun FoodAnalysisReport(
    record: FoodAnalysisRecord,
    imageUri: Uri?,
    imageFile: File?,
    onBack: () -> Unit,
    onEditItem: (Int) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val totals = FoodAnalysisCalculator.total(record)
    val scrollState = rememberScrollState()
    val bitmap = remember(imageUri, imageFile) { decodeFoodImage(context, imageUri, imageFile) }
    var viewportTopPx by remember { mutableStateOf(Float.POSITIVE_INFINITY) }
    var energyBottomPx by remember { mutableStateOf(Float.POSITIVE_INFINITY) }
    val compactHeader = energyBottomPx.isFinite() && energyBottomPx <= viewportTopPx
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .onGloballyPositioned { viewportTopPx = it.positionInRoot().y },
    ) {
        if (bitmap != null) {
            Box(Modifier.fillMaxWidth().height(280.dp)) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "分析原图",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState),
        ) {
            if (bitmap != null) {
                Spacer(Modifier.height(252.dp))
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, top = 18.dp, end = 16.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (bitmap != null) {
                        Box(
                            Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .align(Alignment.CenterHorizontally)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(record.foodName, style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                    FoodNutritionSummary(
                        weightG = totals.weightG,
                        nutrition = totals.nutrition,
                        onEnergyBottomChanged = { energyBottomPx = it },
                    )
                    if (record.items.isNotEmpty()) {
                        Text("食材明细", style = MaterialTheme.typography.titleLarge)
                        record.items.forEachIndexed { index, item ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { onEditItem(index) },
                                shape = RoundedCornerShape(16.dp),
                                colors = gymCardColors(),
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${formatNumber(item.weightG)} g，${formatNumber(item.nutritionPer100g.energyKcal)} kcal/100g",
                                            color = MaterialTheme.colorScheme.outline,
                                            fontSize = 12.sp,
                                        )
                                    }
                                    TextButton(onClick = { onEditItem(index) }) { Text("修改") }
                                }
                            }
                        }
                    }
                    Text("说明", style = MaterialTheme.typography.titleLarge)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = gymCardColors(),
                    ) {
                        Text(
                            record.uncertaintyNote.ifBlank { "营养数据由 AI 估算，可在食材明细中修改重量和每 100g 营养值。" },
                            modifier = Modifier.padding(14.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
        if (bitmap != null && !compactHeader) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.32f)),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = Color.White,
                )
            }
        }
        if (compactHeader) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                    Text("🔥 ${formatNumber(totals.nutrition.energyKcal)} 千卡", color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(record.foodName, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
        } else if (bitmap == null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.97f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("保存到食物分析历史") }
        }
    }
}

@Composable
private fun ReportMacro(label: String, value: Double?, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${formatNumber(value)} g", fontSize = 20.sp)
        Text(label, color = MaterialTheme.colorScheme.outline, fontSize = 12.sp)
    }
}

@Composable
private fun FoodNutritionSummary(
    weightG: Double?,
    nutrition: NutritionPer100g,
    onEnergyBottomChanged: (Float) -> Unit = {},
) {
    val nutrients = remember(nutrition) { reportNutrients(nutrition) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("总重量 ${formatNumber(weightG)} g", color = MaterialTheme.colorScheme.outline, fontSize = 14.sp)
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ),
                )
                .onGloballyPositioned {
                    val position = it.positionInRoot()
                    onEnergyBottomChanged(position.y + it.size.height)
                }
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Text("🔥  ${formatNumber(nutrition.energyKcal)} 千卡", fontSize = 30.sp, color = MaterialTheme.colorScheme.onSurface)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(vertical = 18.dp),
        ) {
            ReportMacro("碳水化合物", nutrition.carbohydrateG, Modifier.weight(1f))
            ReportMacro("蛋白质", nutrition.proteinG, Modifier.weight(1f))
            ReportMacro("脂肪", nutrition.fatG, Modifier.weight(1f))
        }
        FoodNutritionGrid(nutrients)
    }
}

@Composable
private fun FoodNutritionGrid(
    nutrients: List<FoodReportNutrient>,
    title: String? = "营养信息",
) {
    if (nutrients.isEmpty()) return
    title?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
    nutrients.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { nutrient ->
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = gymCardColors(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(nutrient.label, color = MaterialTheme.colorScheme.outline, fontSize = 12.sp)
                        Text("${formatNumber(nutrient.value)} ${nutrient.unit}", fontSize = 18.sp)
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
internal fun FoodAnalysisEditor(
    record: FoodAnalysisRecord,
    itemIndex: Int?,
    onChange: (FoodAnalysisRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editedRecord by remember(record.id) { mutableStateOf(record) }
    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemIndex?.let { index ->
                val editedItem = editedRecord.items.getOrNull(index)
                if (editedItem != null) {
                    item(key = "food-item-$index") {
                        FoodItemEditor(
                            item = editedItem,
                            onChange = { changed ->
                                val updated = replaceFoodAnalysisItem(editedRecord, index, changed)
                                editedRecord = updated
                                onChange(updated)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FoodItemEditor(item: FoodAnalysisItem, onChange: (FoodAnalysisItem) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(item.name, style = MaterialTheme.typography.titleMedium)
        Text("来源：${sourceLabel(item.nutritionSource)}，置信度：${confidenceLabel(item.confidence)}", color = MaterialTheme.colorScheme.outline, fontSize = 11.sp)
        FoodNutritionEditorSection(item, onChange)
    }
}

@Composable
private fun FoodNutritionEditorSection(item: FoodAnalysisItem, onChange: (FoodAnalysisItem) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("营养信息", style = MaterialTheme.typography.titleLarge)
        NumericField("总重量 (g)", item.weightG) { onChange(item.copy(weightG = it)) }
        NutrientField("能量 (kcal/100g)", item, item.nutritionPer100g.energyKcal) { onChange(item.copy(nutritionPer100g = item.nutritionPer100g.copy(energyKcal = it))) }
        NutrientField("能量 (kJ/100g)", item, item.nutritionPer100g.energyKj) { onChange(item.copy(nutritionPer100g = item.nutritionPer100g.copy(energyKj = it))) }
        NutrientField("蛋白质 (g/100g)", item, item.nutritionPer100g.proteinG) { onChange(item.copy(nutritionPer100g = item.nutritionPer100g.copy(proteinG = it))) }
        NutrientField("脂肪 (g/100g)", item, item.nutritionPer100g.fatG) { onChange(item.copy(nutritionPer100g = item.nutritionPer100g.copy(fatG = it))) }
        NutrientField("碳水化合物 (g/100g)", item, item.nutritionPer100g.carbohydrateG) { onChange(item.copy(nutritionPer100g = item.nutritionPer100g.copy(carbohydrateG = it))) }
        NutrientField("膳食纤维 (g/100g)", item, item.nutritionPer100g.fiberG) { onChange(item.copy(nutritionPer100g = item.nutritionPer100g.copy(fiberG = it))) }
        NutrientField("糖 (g/100g)", item, item.nutritionPer100g.sugarsG) { onChange(item.copy(nutritionPer100g = item.nutritionPer100g.copy(sugarsG = it))) }
        NutrientField("钠 (mg/100g)", item, item.nutritionPer100g.sodiumMg) { onChange(item.copy(nutritionPer100g = item.nutritionPer100g.copy(sodiumMg = it))) }
        NutrientField("胆固醇 (mg/100g)", item, item.nutritionPer100g.cholesterolMg) { onChange(item.copy(nutritionPer100g = item.nutritionPer100g.copy(cholesterolMg = it))) }
        FoodNutritionGrid(itemTotalNutrients(item), title = null)
    }
}

private fun itemTotalNutrients(item: FoodAnalysisItem): List<FoodReportNutrient> {
    val totals = FoodAnalysisCalculator.itemTotals(item)
    return listOfNotNull(
        item.weightG?.let { FoodReportNutrient("总重量", it, "g") },
        totals.energyKcal?.let { FoodReportNutrient("总热量", it, "kcal") },
        totals.carbohydrateG?.let { FoodReportNutrient("碳水化合物", it, "g") },
        totals.proteinG?.let { FoodReportNutrient("蛋白质", it, "g") },
        totals.fatG?.let { FoodReportNutrient("脂肪", it, "g") },
    ) + reportNutrients(totals)
}

@Composable
private fun NutrientField(label: String, item: FoodAnalysisItem, value: Double?, onChange: (Double?) -> Unit) {
    NumericField(label, value, onChange)
}

@Composable
private fun NumericField(label: String, value: Double?, onChange: (Double?) -> Unit) {
    var text by remember(value) { mutableStateOf(value?.let(::formatNumber).orEmpty()) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onChange(it.toDoubleOrNull()?.takeIf { number -> number >= 0 })
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun FoodAnalysisHistory(
    records: List<FoodAnalysisRecord>,
    onOpen: (FoodAnalysisRecord) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (records.isEmpty()) {
        GymEmptyState(
            icon = Icons.Rounded.RestaurantMenu,
            title = "暂无食物分析记录",
            subtitle = "拍摄食物或营养成分表并保存后，可在此随时回看与编辑",
            modifier = modifier.fillMaxSize(),
        )
        return
    }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(records, key = { it.id }) { record ->
            val totals = FoodAnalysisCalculator.total(record)
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpen(record) },
                shape = RoundedCornerShape(16.dp),
                colors = gymCardColors(),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(record.foodName, style = MaterialTheme.typography.titleMedium)
                        Text("${foodTypeLabel(record.imageType)}（${record.createdAt.replace('T', ' ').take(19)}）", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                        Text("${formatNumber(totals.weightG)} g，${formatNumber(totals.nutrition.energyKcal)} kcal", fontSize = 13.sp)
                    }
                    IconButton(onClick = { onDelete(record.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "删除")
                    }
                }
            }
        }
    }
}

private fun formatNumber(value: Double?): String = value?.let {
    String.format(Locale.US, "%.2f", it).trimEnd('0').trimEnd('.')
} ?: "未知"

private fun foodTypeLabel(type: String): String = when (type) {
    "meal_photo" -> "食物照片"
    "nutrition_label" -> "营养成分表"
    "ingredient_label" -> "配料表"
    "mixed" -> "食物和标签"
    else -> "未知图片"
}

private fun sourceLabel(source: String): String = when (source) {
    "estimated" -> "AI估算"
    "printed" -> "标签读取"
    "calculated" -> "换算结果"
    else -> "未知"
}

private fun confidenceLabel(confidence: String): String = when (confidence) {
    "high" -> "高"
    "medium" -> "中"
    else -> "低"
}
