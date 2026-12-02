package com.gymstatistics.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymstatistics.data.applyExifOrientation
import com.gymstatistics.data.readExifOrientation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@Composable
internal fun FoodPhotoConfirmation(
    photoFile: File,
    loading: Boolean,
    error: String?,
    onRetake: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var photoRevision by remember(photoFile) { mutableStateOf(0) }
    var rotating by remember(photoFile) { mutableStateOf(false) }
    var rotationError by remember(photoFile) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val bitmap = remember(photoFile, photoRevision) { decodeFoodPhoto(photoFile) }
    fun rotate(direction: FoodPhotoRotation) {
        if (rotating || loading || bitmap == null) return
        rotating = true
        rotationError = null
        scope.launch {
            val rotated = withContext(Dispatchers.IO) { rotateFoodPhoto(photoFile, direction) }
            if (rotated) photoRevision += 1 else rotationError = "旋转照片失败，请重试"
            rotating = false
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
    ) {
        Text("确认照片", style = MaterialTheme.typography.titleLarge)
        Text(
            "确认图片清晰、主体完整后，再发送给 DeepSeek 分析。",
            color = MaterialTheme.colorScheme.outline,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = bitmap,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220))) togetherWith
                        fadeOut(tween(140))
                },
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
                label = "food-photo-preview",
            ) { displayedBitmap ->
                if (displayedBitmap != null) {
                    Image(
                        displayedBitmap.asImageBitmap(),
                        contentDescription = "待确认的食物照片",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    Text("照片加载失败，请重新拍摄", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = { rotate(FoodPhotoRotation.LEFT) },
                enabled = bitmap != null && !loading && !rotating,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.AutoMirrored.Rounded.RotateLeft, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("向左旋转")
            }
            OutlinedButton(
                onClick = { rotate(FoodPhotoRotation.RIGHT) },
                enabled = bitmap != null && !loading && !rotating,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("向右旋转")
            }
        }
        val visibleError = rotationError ?: error
        if (!visibleError.isNullOrBlank()) {
            Text(
                visibleError,
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onRetake,
                enabled = !loading,
                modifier = Modifier.weight(1f),
            ) {
                Text("重新拍摄")
            }
            Button(
                onClick = onConfirm,
                enabled = bitmap != null && !loading && !rotating,
                modifier = Modifier.weight(1f),
            ) {
                Text(if (loading) "正在分析…" else if (rotating) "正在旋转…" else "确认并分析")
            }
        }
    }
}

internal fun decodeFoodPhoto(file: File): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > 2048 || bounds.outHeight / sampleSize > 2048) {
        sampleSize *= 2
    }
    return BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sampleSize },
    )
}

internal fun rotateFoodPhoto(file: File, direction: FoodPhotoRotation): Boolean {
    val bitmap = decodeFoodPhoto(file) ?: return false
    val rotated = Bitmap.createBitmap(
        bitmap,
        0,
        0,
        bitmap.width,
        bitmap.height,
        Matrix().apply { postRotate(direction.degrees) },
        true,
    )
    val temporary = File(file.parentFile, "${file.name}.rotating")
    return try {
        FileOutputStream(temporary).use { output ->
            check(rotated.compress(Bitmap.CompressFormat.JPEG, 95, output))
        }
        temporary.copyTo(file, overwrite = true)
        true
    } catch (_: Exception) {
        false
    } finally {
        temporary.delete()
        if (rotated !== bitmap) rotated.recycle()
        bitmap.recycle()
    }
}

internal fun decodeFoodImage(context: Context, uri: Uri?, file: File?): Bitmap? {
    if (file != null) return decodeFoodPhoto(file)
    if (uri == null) return null
    val orientation = readExifOrientation(context, uri)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > 2048 || bounds.outHeight / sampleSize > 2048) sampleSize *= 2
    val decoded = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sampleSize })
    } ?: return null
    return applyExifOrientation(decoded, orientation)
}

internal fun createFoodCameraFile(context: Context): File = File.createTempFile("food-analysis-", ".jpg", context.cacheDir)
