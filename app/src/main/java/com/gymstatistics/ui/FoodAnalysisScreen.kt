package com.gymstatistics.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import com.gymstatistics.data.applyExifOrientation
import com.gymstatistics.data.readExifOrientation
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gymstatistics.GymViewModel
import com.gymstatistics.data.FoodAnalysisCalculator
import com.gymstatistics.data.FoodAnalysisItem
import com.gymstatistics.data.FoodAnalysisRecord
import com.gymstatistics.data.NutritionPer100g
import com.gymstatistics.data.replaceFoodAnalysisItem
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class FoodPage { HISTORY }

private enum class FoodPanel { CAMERA, CONFIRMATION, REPORT, EDITOR, HISTORY }

private sealed interface FoodPanelState {
    val kind: FoodPanel

    data object Camera : FoodPanelState {
        override val kind = FoodPanel.CAMERA
    }

    data class Confirmation(val photo: File) : FoodPanelState {
        override val kind = FoodPanel.CONFIRMATION
    }

    data class Report(
        val record: FoodAnalysisRecord,
        val imageUri: Uri?,
        val imageFile: File?,
    ) : FoodPanelState {
        override val kind = FoodPanel.REPORT
    }

    data class Editor(
        val record: FoodAnalysisRecord,
        val itemIndex: Int?,
    ) : FoodPanelState {
        override val kind = FoodPanel.EDITOR
    }

    data class History(val records: List<FoodAnalysisRecord>) : FoodPanelState {
        override val kind = FoodPanel.HISTORY
    }
}

private fun isFoodPanelBackNavigation(initial: FoodPanel, target: FoodPanel): Boolean = when (target) {
    FoodPanel.CAMERA -> initial != FoodPanel.CAMERA
    FoodPanel.REPORT -> initial == FoodPanel.EDITOR
    FoodPanel.HISTORY -> initial == FoodPanel.REPORT
    else -> false
}

internal enum class FoodPhotoRotation(val degrees: Float) {
    LEFT(-90f),
    RIGHT(90f),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodAnalysisScreen(viewModel: GymViewModel, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val state = viewModel.foodState
    var page by remember { mutableStateOf<FoodPage?>(null) }
    var draft by remember { mutableStateOf<FoodAnalysisRecord?>(null) }
    var editingItemIndex by remember { mutableStateOf<Int?>(null) }
    var report by remember { mutableStateOf<FoodAnalysisRecord?>(null) }
    var reportImageUri by remember { mutableStateOf<Uri?>(null) }
    var reportCameraFile by remember { mutableStateOf<File?>(null) }
    var reportFromHistory by remember { mutableStateOf(false) }
    var imageSaveFailure by remember { mutableStateOf<FoodAnalysisRecord?>(null) }
    var showKeyDialog by remember { mutableStateOf(false) }
    var deleteId by remember { mutableStateOf<String?>(null) }
    var captureError by remember { mutableStateOf<String?>(null) }
    var capturedPhoto by remember { mutableStateOf<File?>(null) }
    var cameraEntryReady by remember { mutableStateOf(false) }
    var cameraPermissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        cameraPermissionGranted = it
    }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            reportFromHistory = false
            reportImageUri = uri
            reportCameraFile = null
            viewModel.analyzeFoodImage(uri)
        }
    }

    fun leaveReport() {
        reportCameraFile?.delete()
        reportCameraFile = null
        reportImageUri = null
        report = null
        if (reportFromHistory) {
            page = FoodPage.HISTORY
        }
        reportFromHistory = false
        viewModel.clearFoodAnalysisResult()
    }
    fun saveReport(record: FoodAnalysisRecord) {
        val normalized = record.copy(totalWeightG = FoodAnalysisCalculator.total(record).weightG)
        val sourceImage = reportImageUri
        viewModel.saveFoodAnalysis(
            record = normalized,
            sourceImage = sourceImage,
            onImageSaveFailed = { imageSaveFailure = normalized },
            onSaved = {
                if (reportFromHistory) {
                    leaveReport()
                } else if (sourceImage == null) {
                    report = normalized
                    draft = null
                } else {
                    leaveReport()
                }
            },
        )
    }

    LaunchedEffect(Unit) {
        viewModel.clearFoodAnalysisResult()
        cameraEntryReady = true
        if (!cameraPermissionGranted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    LaunchedEffect(state.foodAnalysisResult?.id) {
        if (cameraEntryReady) {
            state.foodAnalysisResult?.let { result ->
                capturedPhoto = null
                reportFromHistory = false
                report = result
            }
        }
    }
    BackHandler {
        when {
            showKeyDialog -> showKeyDialog = false
            capturedPhoto != null -> {
                capturedPhoto?.delete()
                capturedPhoto = null
                reportCameraFile = null
                reportImageUri = null
                viewModel.clearFoodAnalysisResult()
            }
            draft != null -> {
                report = draft
                draft = null
                editingItemIndex = null
            }
            report != null -> {
                leaveReport()
            }
            page != null -> {
                page = null
                reportFromHistory = false
                viewModel.clearFoodAnalysisResult()
            }
            else -> {
                viewModel.clearFoodAnalysisResult()
                onBack()
            }
        }
    }

    Scaffold(
        topBar = {
            if (draft != null || page != null) {
                TopAppBar(
                    title = { Text(if (page != null) "食物分析历史" else "分析结果") },
                    navigationIcon = {
                        IconButton(onClick = {
                            when {
                                draft != null -> {
                                    report = draft
                                    draft = null
                                    editingItemIndex = null
                                    viewModel.clearFoodAnalysisResult()
                                }
                                page != null -> {
                                    page = null
                                    reportFromHistory = false
                                    viewModel.clearFoodAnalysisResult()
                                }
                                else -> {
                                    viewModel.clearFoodAnalysisResult()
                                    onBack()
                                }
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                )
            }
        },
    ) { padding ->
        val foodPanel = when {
            draft != null -> FoodPanelState.Editor(draft!!, editingItemIndex)
            report != null -> FoodPanelState.Report(
                record = report!!,
                imageUri = reportImageUri,
                imageFile = historyImageFile(context, report!!),
            )
            capturedPhoto != null -> FoodPanelState.Confirmation(capturedPhoto!!)
            page != null -> FoodPanelState.History(state.foodAnalyses)
            else -> FoodPanelState.Camera
        }
        AnimatedContent(
            targetState = foodPanel,
            transitionSpec = {
                if (isFoodPanelBackNavigation(initialState.kind, targetState.kind)) {
                    slideInHorizontally(initialOffsetX = { -it }) togetherWith
                        slideOutHorizontally(targetOffsetX = { it })
                } else {
                    slideInHorizontally(initialOffsetX = { it }) togetherWith
                        slideOutHorizontally(targetOffsetX = { -it })
                }
            },
            contentKey = { it.kind },
            label = "food-analysis-panel",
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) { panel ->
            when (panel.kind) {
                FoodPanel.EDITOR -> (panel as? FoodPanelState.Editor)?.let { currentPanel ->
                    FoodAnalysisEditor(
                        record = currentPanel.record,
                        itemIndex = currentPanel.itemIndex,
                        onChange = {
                            draft = it
                            report = it
                        },
                    )
                }
                FoodPanel.REPORT -> (panel as? FoodPanelState.Report)?.let { currentPanel ->
                    FoodAnalysisReport(
                        record = currentPanel.record,
                        imageUri = currentPanel.imageUri,
                        imageFile = currentPanel.imageFile,
                        onBack = ::leaveReport,
                        onEditItem = { index ->
                            editingItemIndex = index
                            draft = currentPanel.record
                        },
                        onSave = { saveReport(currentPanel.record) },
                    )
                }
                FoodPanel.CONFIRMATION -> (panel as? FoodPanelState.Confirmation)?.let { currentPanel ->
                    FoodPhotoConfirmation(
                        photoFile = currentPanel.photo,
                        loading = state.foodAnalysisLoading,
                        error = captureError ?: state.foodAnalysisError,
                        onRetake = {
                            capturedPhoto?.delete()
                            capturedPhoto = null
                            reportCameraFile = null
                            reportImageUri = null
                            captureError = null
                            viewModel.clearFoodAnalysisResult()
                        },
                        onConfirm = {
                            if (!state.deepSeekKeyConfigured) {
                                showKeyDialog = true
                            } else {
                                capturedPhoto?.let { confirmedPhoto ->
                                    reportCameraFile = confirmedPhoto
                                    reportImageUri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        confirmedPhoto,
                                    )
                                    viewModel.analyzeFoodImage(reportImageUri!!)
                                }
                            }
                        },
                    )
                }
                FoodPanel.HISTORY -> (panel as? FoodPanelState.History)?.let { currentPanel ->
                    FoodAnalysisHistory(
                    records = currentPanel.records,
                    onOpen = {
                        page = null
                        reportFromHistory = true
                        reportImageUri = null
                        reportCameraFile = null
                        report = it
                    },
                    onDelete = { deleteId = it },
                    )
                }
                FoodPanel.CAMERA -> FoodCameraSurface(
                    cameraPermissionGranted = cameraPermissionGranted,
                    loading = state.foodAnalysisLoading,
                    error = captureError ?: state.foodAnalysisError,
                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onBack = {
                        viewModel.clearFoodAnalysisResult()
                        captureError = null
                        onBack()
                    },
                    onSettings = {
                        showKeyDialog = true
                    },
                    onGallery = {
                        captureError = null
                        if (state.deepSeekKeyConfigured) galleryPicker.launch("image/*") else showKeyDialog = true
                    },
                    onCapture = { cameraView ->
                        when {
                            !cameraPermissionGranted -> {
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                                false
                            }
                            !state.deepSeekKeyConfigured -> {
                                showKeyDialog = true
                                false
                            }
                            cameraView == null -> {
                                captureError = "相机正在启动，请稍后再试"
                                false
                            }
                            state.foodAnalysisLoading -> false
                            else -> {
                                captureError = null
                                val file = createFoodCameraFile(context)
                                cameraView.takePicture(
                                    file,
                                    onSaved = { capturedPhoto = file },
                                    onError = {
                                        file.delete()
                                        captureError = "拍照失败：$it"
                                    },
                                )
                                true
                            }
                        }
                    },
                    onHistory = {
                        viewModel.clearFoodAnalysisResult()
                        reportFromHistory = false
                        page = FoodPage.HISTORY
                    },
                )
            }
        }
    }

    if (showKeyDialog) {
        DeepSeekApiKeyDialog(
            configured = state.deepSeekKeyConfigured,
            endpoint = state.aiEndpoint,
            model = state.aiModel,
            onSave = viewModel::saveAiSettings,
            onDelete = viewModel::clearDeepSeekApiKey,
            onDismiss = { showKeyDialog = false },
            onFetchModels = viewModel::fetchAiModels,
        )
    }

    deleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("删除分析记录") },
            text = { Text("确定删除这条食物分析记录吗？") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteFoodAnalysis(id)
                    deleteId = null
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("取消") } },
        )
    }

    imageSaveFailure?.let { failedRecord ->
        AlertDialog(
            onDismissRequest = { imageSaveFailure = null },
            title = { Text("原图保存失败") },
            text = { Text("营养分析结果仍可保存。你可以重试保存原图，或仅保存文本分析记录。") },
            confirmButton = {
                TextButton(onClick = {
                    imageSaveFailure = null
                    saveReport(failedRecord)
                }) { Text("重试") }
            },
            dismissButton = {
                TextButton(onClick = {
                    imageSaveFailure = null
                    viewModel.saveFoodAnalysisWithoutImage(failedRecord)
                    leaveReport()
                }) { Text("仅保存文本") }
            },
        )
    }
}

@Composable
private fun FoodCameraSurface(
    cameraPermissionGranted: Boolean,
    loading: Boolean,
    error: String?,
    onRequestPermission: () -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onGallery: () -> Unit,
    onCapture: (FoodCameraView?) -> Boolean,
    onHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var cameraView by remember { mutableStateOf<FoodCameraView?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val letterboxColor = MaterialTheme.colorScheme.surface.toArgb()
    val cameraControlColor = MaterialTheme.colorScheme.primary
    val cameraControlContentColor = MaterialTheme.colorScheme.onPrimary
    var controlsVisible by remember { mutableStateOf(false) }
    val flashAlpha = remember { Animatable(0f) }
    val animationScope = rememberCoroutineScope()
    val shutterInteractionSource = remember { MutableInteractionSource() }
    val shutterPressed by shutterInteractionSource.collectIsPressedAsState()
    val shutterScale by animateFloatAsState(
        targetValue = if (shutterPressed) 0.88f else 1f,
        animationSpec = tween(130),
        label = "food-camera-shutter-scale",
    )
    LaunchedEffect(Unit) { controlsVisible = true }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> cameraView?.stop()
                Lifecycle.Event.ON_RESUME -> cameraView?.start()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            cameraView?.stop()
        }
    }
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        if (cameraPermissionGranted) {
            AndroidView(
                factory = {
                    FoodCameraView(it).also { view ->
                        view.setBackgroundColor(letterboxColor)
                        cameraView = view
                        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            view.start()
                        }
                    }
                },
                update = {
                    cameraView = it
                    it.setBackgroundColor(letterboxColor)
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("需要相机权限才能拍摄食物照片", color = Color.White)
                TextButton(onClick = onRequestPermission) { Text("允许相机权限") }
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = flashAlpha.value }
                .background(Color.White),
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(240)) + slideInVertically(tween(240)) { -it / 4 },
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.padding(12.dp).size(56.dp).clip(CircleShape).background(cameraControlColor),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = cameraControlContentColor,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(240)) + slideInVertically(tween(240)) { -it / 4 },
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            IconButton(
                onClick = onSettings,
                modifier = Modifier
                    .padding(12.dp)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(cameraControlColor)
                    .semantics { contentDescription = "配置 API Key" },
            ) {
                Icon(
                    Icons.Rounded.Key,
                    contentDescription = null,
                    tint = cameraControlContentColor,
                    modifier = Modifier.size(30.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 4 },
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CameraCornerAction(CameraActionIcon.GALLERY, "相册", onGallery,
                    backgroundColor = cameraControlColor,
                    contentColor = cameraControlContentColor,
                )
                IconButton(
                    onClick = {
                        if (onCapture(cameraView)) {
                            animationScope.launch {
                                flashAlpha.snapTo(0.48f)
                                flashAlpha.animateTo(0f, tween(250))
                            }
                        }
                    },
                    enabled = !loading,
                    interactionSource = shutterInteractionSource,
                    modifier = Modifier
                        .size(84.dp)
                        .graphicsLayer { scaleX = shutterScale; scaleY = shutterScale }
                        .clip(CircleShape)
                        .background(cameraControlColor)
                        .semantics { contentDescription = "拍摄照片" },
                ) {
                    Box(
                        Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(cameraControlContentColor)
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(cameraControlColor),
                    )
                }
                CameraCornerAction(CameraActionIcon.HISTORY, "历史", onHistory,
                    backgroundColor = cameraControlColor,
                    contentColor = cameraControlContentColor,
                )
            }
        }

        if (loading) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = Color.White)
                    Spacer(Modifier.width(10.dp))
                    Text("正在分析图片…", color = Color.White)
                }
            }
        }
        if (!error.isNullOrBlank()) {
            Text(
                error,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xCC8B0000))
                    .padding(12.dp),
                fontSize = 13.sp,
            )
        }
    }
}

internal enum class CameraActionIcon(val imageVector: ImageVector) {
    GALLERY(Icons.Rounded.PhotoLibrary),
    HISTORY(Icons.Rounded.History),
}

@Composable
private fun CameraCornerAction(
    icon: CameraActionIcon,
    label: String,
    onClick: () -> Unit,
    backgroundColor: Color,
    contentColor: Color,
) {
    Column(
        modifier = Modifier
            .size(76.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(backgroundColor)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon.imageVector, contentDescription = null, tint = contentColor, modifier = Modifier.size(32.dp))
        Text(label, color = contentColor, fontSize = 13.sp)
    }
}
