package com.warplayer.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.BgDark
import com.warplayer.app.ui.theme.SurfaceDark
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class CoverAspectPreset(val label: String, val ratio: Float) {
    SQUARE("1:1 Square", 1f),
    VIDEO("16:9 Video", 16f / 9f),
    CLASSIC("4:3", 4f / 3f),
    PORTRAIT("3:4", 3f / 4f)
}

/**
 * Fullscreen interactive cover image cropper & framing editor (like Smart MP3 Tag Editor).
 * Supports pinch-to-zoom, drag-to-pan, zoom slider, 90° rotation, aspect ratio presets,
 * rule-of-thirds guides, and an optional circular disc preview ring for audio covers.
 */
@Composable
fun CoverCropDialog(
    imageUri: Uri,
    title: String = "Adjust Cover Photo",
    defaultAspect: CoverAspectPreset = CoverAspectPreset.SQUARE,
    showCircleGuide: Boolean = false,
    accentColor: Color = AccentOrange,
    onConfirm: (cropRectNormalized: RectF, rotationDegrees: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedAspect by remember(imageUri) { mutableStateOf(defaultAspect) }
    var rotationDegrees by remember(imageUri) { mutableIntStateOf(0) }
    var zoom by remember(imageUri) { mutableFloatStateOf(1f) }
    var panX by remember(imageUri) { mutableFloatStateOf(0f) }
    var panY by remember(imageUri) { mutableFloatStateOf(0f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    var previewBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(imageUri) { mutableStateOf(true) }

    LaunchedEffect(imageUri, rotationDegrees) {
        isLoading = true
        val bmp = withContext(Dispatchers.IO) {
            loadPreviewBitmap(context, imageUri, rotationDegrees, maxDim = 1080)
        }
        previewBitmap = bmp
        isLoading = false
        // Reset pan/zoom when rotation changes so image stays cleanly framed
        zoom = 1f
        panX = 0f
        panY = 0f
    }

    // Clamp pan whenever aspect or zoom changes
    fun computeClampedGeometry(
        cw: Float,
        ch: Float,
        bw: Float,
        bh: Float,
        aspect: Float,
        curZoom: Float,
        curPanX: Float,
        curPanY: Float
    ): CropGeometry {
        val pad = minOf(cw, ch) * 0.08f
        val maxW = (cw - 2f * pad).coerceAtLeast(1f)
        val maxH = (ch - 2f * pad).coerceAtLeast(1f)
        val cropW = minOf(maxW, maxH * aspect)
        val cropH = cropW / aspect
        val cropLeft = (cw - cropW) / 2f
        val cropTop = (ch - cropH) / 2f

        val baseScale = maxOf(cropW / bw, cropH / bh)
        val dispW = bw * baseScale * curZoom
        val dispH = bh * baseScale * curZoom
        val maxPanX = ((dispW - cropW) / 2f).coerceAtLeast(0f)
        val maxPanY = ((dispH - cropH) / 2f).coerceAtLeast(0f)
        val clampedPanX = curPanX.coerceIn(-maxPanX, maxPanX)
        val clampedPanY = curPanY.coerceIn(-maxPanY, maxPanY)
        val imgLeft = cw / 2f + clampedPanX - dispW / 2f
        val imgTop = ch / 2f + clampedPanY - dispH / 2f

        return CropGeometry(
            cropLeft = cropLeft,
            cropTop = cropTop,
            cropW = cropW,
            cropH = cropH,
            imgLeft = imgLeft,
            imgTop = imgTop,
            dispW = dispW,
            dispH = dispH,
            clampedPanX = clampedPanX,
            clampedPanY = clampedPanY
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val navBarBottom = androidx.compose.foundation.layout.WindowInsets.navigationBars
            .asPaddingValues()
            .calculateBottomPadding()
        // Guarantee clearance above 3-button or gesture nav bars even if a Dialog window reports 0dp insets
        val safeBottomPadding = if (navBarBottom > 0.dp) navBarBottom + 12.dp else 56.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
                .statusBarsPadding()
                .padding(bottom = safeBottomPadding)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel", tint = TextPrimary)
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        rotationDegrees = (rotationDegrees + 90) % 360
                    }
                ) {
                    Icon(Icons.Default.RotateRight, contentDescription = "Rotate 90°", tint = TextPrimary)
                }
                IconButton(
                    onClick = {
                        zoom = 1f
                        panX = 0f
                        panY = 0f
                    }
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reset", tint = TextSecondary)
                }
            }

            // Interactive Crop Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black)
                    .onSizeChanged { canvasSize = it },
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (isLoading || bmp == null) {
                    CircularProgressIndicator(color = accentColor)
                } else {
                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(bmp, selectedAspect, canvasSize) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    val newZoom = (zoom * gestureZoom).coerceIn(1f, 6f)
                                    val g = computeClampedGeometry(
                                        cw = canvasSize.width.toFloat(),
                                        ch = canvasSize.height.toFloat(),
                                        bw = bmp.width.toFloat(),
                                        bh = bmp.height.toFloat(),
                                        aspect = selectedAspect.ratio,
                                        curZoom = newZoom,
                                        curPanX = panX + pan.x,
                                        curPanY = panY + pan.y
                                    )
                                    zoom = newZoom
                                    panX = g.clampedPanX
                                    panY = g.clampedPanY
                                }
                            }
                    ) {
                        val g = computeClampedGeometry(
                            cw = size.width,
                            ch = size.height,
                            bw = bmp.width.toFloat(),
                            bh = bmp.height.toFloat(),
                            aspect = selectedAspect.ratio,
                            curZoom = zoom,
                            curPanX = panX,
                            curPanY = panY
                        )

                        // Draw positioned & scaled image
                        drawImage(
                            image = imageBitmap,
                            dstOffset = IntOffset(g.imgLeft.roundToInt(), g.imgTop.roundToInt()),
                            dstSize = IntSize(g.dispW.roundToInt().coerceAtLeast(1), g.dispH.roundToInt().coerceAtLeast(1))
                        )

                        // Dark scrim outside the crop box
                        val scrim = Color.Black.copy(alpha = 0.66f)
                        val cropRight = g.cropLeft + g.cropW
                        val cropBottom = g.cropTop + g.cropH
                        // Top
                        drawRect(scrim, topLeft = Offset.Zero, size = Size(size.width, g.cropTop.coerceAtLeast(0f)))
                        // Bottom
                        drawRect(scrim, topLeft = Offset(0f, cropBottom), size = Size(size.width, (size.height - cropBottom).coerceAtLeast(0f)))
                        // Left
                        drawRect(scrim, topLeft = Offset(0f, g.cropTop), size = Size(g.cropLeft.coerceAtLeast(0f), g.cropH))
                        // Right
                        drawRect(scrim, topLeft = Offset(cropRight, g.cropTop), size = Size((size.width - cropRight).coerceAtLeast(0f), g.cropH))

                        // Rule-of-thirds grid lines
                        val gridColor = Color.White.copy(alpha = 0.3f)
                        for (i in 1..2) {
                            val gx = g.cropLeft + g.cropW * i / 3f
                            drawLine(gridColor, Offset(gx, g.cropTop), Offset(gx, cropBottom), strokeWidth = 1f)
                            val gy = g.cropTop + g.cropH * i / 3f
                            drawLine(gridColor, Offset(g.cropLeft, gy), Offset(cropRight, gy), strokeWidth = 1f)
                        }

                        // Optional circular disc guide when framing 1:1 audio covers
                        if (showCircleGuide && selectedAspect == CoverAspectPreset.SQUARE) {
                            drawCircle(
                                color = accentColor.copy(alpha = 0.55f),
                                radius = g.cropW / 2f,
                                center = Offset(g.cropLeft + g.cropW / 2f, g.cropTop + g.cropH / 2f),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }

                        // Crop box border
                        drawRect(
                            color = Color.White.copy(alpha = 0.92f),
                            topLeft = Offset(g.cropLeft, g.cropTop),
                            size = Size(g.cropW, g.cropH),
                            style = Stroke(width = 2.dp.toPx())
                        )

                        // Corner accent brackets
                        val cornerLen = 20.dp.toPx()
                        val cornerStroke = 3.5.dp.toPx()
                        // Top-left
                        drawLine(accentColor, Offset(g.cropLeft, g.cropTop), Offset(g.cropLeft + cornerLen, g.cropTop), cornerStroke)
                        drawLine(accentColor, Offset(g.cropLeft, g.cropTop), Offset(g.cropLeft, g.cropTop + cornerLen), cornerStroke)
                        // Top-right
                        drawLine(accentColor, Offset(cropRight - cornerLen, g.cropTop), Offset(cropRight, g.cropTop), cornerStroke)
                        drawLine(accentColor, Offset(cropRight, g.cropTop), Offset(cropRight, g.cropTop + cornerLen), cornerStroke)
                        // Bottom-left
                        drawLine(accentColor, Offset(g.cropLeft, cropBottom), Offset(g.cropLeft + cornerLen, cropBottom), cornerStroke)
                        drawLine(accentColor, Offset(g.cropLeft, cropBottom - cornerLen), Offset(g.cropLeft, cropBottom), cornerStroke)
                        // Bottom-right
                        drawLine(accentColor, Offset(cropRight - cornerLen, cropBottom), Offset(cropRight, cropBottom), cornerStroke)
                        drawLine(accentColor, Offset(cropRight, cropBottom - cornerLen), Offset(cropRight, cropBottom), cornerStroke)
                    }
                }
            }

            // Bottom Controls Panel: Zoom slider + Aspect Ratio chips + Save button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Drag to move • Pinch or slide to zoom",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ZoomIn, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = zoom,
                        onValueChange = { nextZoom ->
                            zoom = nextZoom
                            previewBitmap?.let { bmp ->
                                if (canvasSize.width > 0 && canvasSize.height > 0) {
                                    val g = computeClampedGeometry(
                                        cw = canvasSize.width.toFloat(),
                                        ch = canvasSize.height.toFloat(),
                                        bw = bmp.width.toFloat(),
                                        bh = bmp.height.toFloat(),
                                        aspect = selectedAspect.ratio,
                                        curZoom = nextZoom,
                                        curPanX = panX,
                                        curPanY = panY
                                    )
                                    panX = g.clampedPanX
                                    panY = g.clampedPanY
                                }
                            }
                        },
                        valueRange = 1f..5f,
                        colors = SliderDefaults.colors(
                            thumbColor = accentColor,
                            activeTrackColor = accentColor
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.1fx", zoom),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        modifier = Modifier.width(38.dp)
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CoverAspectPreset.entries) { preset ->
                        val isSel = selectedAspect == preset
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                selectedAspect = preset
                                previewBitmap?.let { bmp ->
                                    if (canvasSize.width > 0 && canvasSize.height > 0) {
                                        val g = computeClampedGeometry(
                                            cw = canvasSize.width.toFloat(),
                                            ch = canvasSize.height.toFloat(),
                                            bw = bmp.width.toFloat(),
                                            bh = bmp.height.toFloat(),
                                            aspect = preset.ratio,
                                            curZoom = zoom,
                                            curPanX = panX,
                                            curPanY = panY
                                        )
                                        panX = g.clampedPanX
                                        panY = g.clampedPanY
                                    }
                                }
                            },
                            label = { Text(preset.label) },
                            shape = RoundedCornerShape(20.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.24f),
                                selectedLabelColor = accentColor
                            )
                        )
                    }
                }

                Button(
                    onClick = {
                        val bmp = previewBitmap
                        if (bmp != null && canvasSize.width > 0 && canvasSize.height > 0) {
                            val g = computeClampedGeometry(
                                cw = canvasSize.width.toFloat(),
                                ch = canvasSize.height.toFloat(),
                                bw = bmp.width.toFloat(),
                                bh = bmp.height.toFloat(),
                                aspect = selectedAspect.ratio,
                                curZoom = zoom,
                                curPanX = panX,
                                curPanY = panY
                            )
                            val cropRight = g.cropLeft + g.cropW
                            val cropBottom = g.cropTop + g.cropH
                            val normLeft = ((g.cropLeft - g.imgLeft) / g.dispW).coerceIn(0f, 0.99f)
                            val normTop = ((g.cropTop - g.imgTop) / g.dispH).coerceIn(0f, 0.99f)
                            val normRight = ((cropRight - g.imgLeft) / g.dispW).coerceIn(normLeft + 0.01f, 1f)
                            val normBottom = ((cropBottom - g.imgTop) / g.dispH).coerceIn(normTop + 0.01f, 1f)
                            onConfirm(RectF(normLeft, normTop, normRight, normBottom), rotationDegrees)
                        } else {
                            onConfirm(RectF(0f, 0f, 1f, 1f), rotationDegrees)
                        }
                    },
                    enabled = !isLoading && previewBitmap != null,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Cover", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private data class CropGeometry(
    val cropLeft: Float,
    val cropTop: Float,
    val cropW: Float,
    val cropH: Float,
    val imgLeft: Float,
    val imgTop: Float,
    val dispW: Float,
    val dispH: Float,
    val clampedPanX: Float,
    val clampedPanY: Float
)

private fun loadPreviewBitmap(
    context: Context,
    imageUri: Uri,
    rotationDegrees: Int,
    maxDim: Int
): Bitmap? {
    val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching {
            val source = if (imageUri.scheme == "file" && !imageUri.path.isNullOrBlank()) {
                ImageDecoder.createSource(java.io.File(imageUri.path!!))
            } else {
                ImageDecoder.createSource(context.contentResolver, imageUri)
            }
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                if (w > maxDim || h > maxDim) {
                    val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
                    decoder.setTargetSize((w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1))
                }
            }
        }.getOrNull()
    } else null

    val base = decoded ?: runCatching {
        val rawBytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() } ?: return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
    }.getOrNull() ?: return null

    return if (rotationDegrees % 360 != 0) {
        val matrix = Matrix().apply { postRotate((rotationDegrees % 360).toFloat()) }
        Bitmap.createBitmap(base, 0, 0, base.width, base.height, matrix, true).also {
            if (it !== base) base.recycle()
        }
    } else {
        base
    }
}
