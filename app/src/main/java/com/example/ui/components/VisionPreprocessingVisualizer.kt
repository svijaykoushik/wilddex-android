package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ai.VisionPreprocessingPreview
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.ElectricGold
import com.example.ui.theme.InkCharcoal
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.WildDexCrimson
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun VisionPreprocessingVisualizer(
    photoUri: String,
    previewBitmap: android.graphics.Bitmap?,
    preprocessingPreview: VisionPreprocessingPreview?,
    modifier: Modifier = Modifier
) {
    val progress = remember(photoUri, preprocessingPreview?.engineLabel) {
        Animatable(0f)
    }

    LaunchedEffect(photoUri, preprocessingPreview?.engineLabel) {
        progress.snapTo(0f)
        // Phase 1: Original photo + crop/frame reticle acquisition
        progress.animateTo(
            targetValue = 0.35f,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
        )
        // Phase 2: Smooth morph/zoom from original crop region into final model input
        progress.animateTo(
            targetValue = 1.0f,
            animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
        )
    }

    val p = progress.value
    val activeStep = when {
        p < 0.35f -> 0
        p < 0.88f -> 1
        else -> 2
    }

    val sweepTransition = rememberInfiniteTransition(label = "modelScanSweep")
    val sweepFraction by sweepTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1250, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sweepFraction"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("vision_preprocessing_visualizer"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(InkCharcoal)
                .clipToBounds()
        ) {
            val density = LocalDensity.current
            val boxWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val boxHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
            val insetPx = with(density) { 14.dp.toPx() }
            val topHeaderReservePx = with(density) { 36.dp.toPx() }

            if (preprocessingPreview != null && previewBitmap != null) {
                val srcW = preprocessingPreview.sourceWidth.coerceAtLeast(1).toFloat()
                val srcH = preprocessingPreview.sourceHeight.coerceAtLeast(1).toFloat()

                val availW = (boxWidthPx - insetPx * 2f).coerceAtLeast(1f)
                val availH = (boxHeightPx - insetPx - topHeaderReservePx).coerceAtLeast(1f)
                val centerY = topHeaderReservePx + availH / 2f
                val centerX = boxWidthPx / 2f

                // Original photo fitted cleanly inside the dark viewfinder without pre-cropping
                val origFitScale = min(availW / srcW, availH / srcH)
                val origW = srcW * origFitScale
                val origH = srcH * origFitScale
                val origRect = Rect(
                    left = centerX - origW / 2f,
                    top = centerY - origH / 2f,
                    right = centerX + origW / 2f,
                    bottom = centerY + origH / 2f
                )

                // Exact crop region within origRect
                val normL = (preprocessingPreview.cropLeft / srcW).coerceIn(0f, 1f)
                val normT = (preprocessingPreview.cropTop / srcH).coerceIn(0f, 1f)
                val normR = (preprocessingPreview.cropRight / srcW).coerceIn(normL, 1f)
                val normB = (preprocessingPreview.cropBottom / srcH).coerceIn(normT, 1f)

                val cropInOrigRect = Rect(
                    left = origRect.left + normL * origW,
                    top = origRect.top + normT * origH,
                    right = origRect.left + normR * origW,
                    bottom = origRect.top + normB * origH
                )

                // Final target display rect for what the model actually receives
                val targetRect = if (preprocessingPreview.isCroppedSquare) {
                    val side = min(availW, availH) * 0.92f
                    Rect(
                        left = centerX - side / 2f,
                        top = centerY - side / 2f,
                        right = centerX + side / 2f,
                        bottom = centerY + side / 2f
                    )
                } else {
                    origRect
                }

                // Morph progress for Phase 2 (0f -> 1f as p goes 0.35f -> 0.92f)
                val morphT = ((p - 0.35f) / 0.57f).coerceIn(0f, 1f)
                val easedMorphT = FastOutSlowInEasing.transform(morphT)

                // Reticle settle progress for Phase 1 (0f -> 1f as p goes 0f -> 0.32f)
                val reticleT = (p / 0.32f).coerceIn(0f, 1f)

                // Current animated crop window
                val activeRect = lerpRect(cropInOrigRect, targetRect, easedMorphT)

                // Scale & translate the original full photo so its crop region tracks activeRect smoothly
                val cropScaleInOrig = (activeRect.width / cropInOrigRect.width.coerceAtLeast(1f))
                val fullPhotoW = origW * cropScaleInOrig
                val fullPhotoH = origH * cropScaleInOrig
                val fullPhotoLeft = activeRect.left - normL * fullPhotoW
                val fullPhotoTop = activeRect.top - normT * fullPhotoH

                // Alpha of the original full photo outside the crop window (dims in Phase 1, fades away in Phase 2)
                val outerPhotoAlpha = if (preprocessingPreview.isCroppedSquare) {
                    (1f - easedMorphT * 1.15f).coerceIn(0f, 1f)
                } else {
                    1f
                }

                val origImageBitmap = remember(previewBitmap) { previewBitmap.asImageBitmap() }
                val inputImageBitmap = remember(preprocessingPreview.modelInputBitmap) {
                    preprocessingPreview.modelInputBitmap?.asImageBitmap()
                }

                // Layer 1: Original full photo moving/zooming seamlessly
                if (outerPhotoAlpha > 0.01f) {
                    Image(
                        bitmap = origImageBitmap,
                        contentDescription = "Original selected photo",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .offset {
                                IntOffset(fullPhotoLeft.roundToInt(), fullPhotoTop.roundToInt())
                            }
                            .size(
                                width = with(density) { fullPhotoW.toDp() },
                                height = with(density) { fullPhotoH.toDp() }
                            )
                            .graphicsLayer { alpha = outerPhotoAlpha }
                    )
                }

                // Layer 2: Scrim dimming the excluded outer wings around activeRect (only when center-cropped)
                if (preprocessingPreview.isCenterCropped) {
                    val scrimAlpha = (reticleT * 0.65f) * (1f - easedMorphT * 0.7f)
                    if (scrimAlpha > 0.01f) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val outer = Path().apply {
                                addRect(Rect(0f, 0f, size.width, size.height))
                            }
                            val inner = Path().apply {
                                addRect(activeRect)
                            }
                            val masked = Path.combine(
                                androidx.compose.ui.graphics.PathOperation.Difference,
                                outer,
                                inner
                            )
                            drawPath(
                                path = masked,
                                color = InkCharcoal.copy(alpha = scrimAlpha)
                            )
                        }
                    }
                }

                // Layer 3: Final exact model-input bitmap inside activeRect (fades in cleanly to reveal exact tensor resolution)
                if (preprocessingPreview.isCroppedSquare && inputImageBitmap != null) {
                    val tensorRevealAlpha = ((easedMorphT - 0.35f) / 0.55f).coerceIn(0f, 1f)
                    if (tensorRevealAlpha > 0.01f) {
                        Image(
                            bitmap = inputImageBitmap,
                            contentDescription = "Model input preview for ${preprocessingPreview.engineLabel}",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .offset {
                                    IntOffset(activeRect.left.roundToInt(), activeRect.top.roundToInt())
                                }
                                .size(
                                    width = with(density) { activeRect.width.toDp() },
                                    height = with(density) { activeRect.height.toDp() }
                                )
                                .graphicsLayer { alpha = tensorRevealAlpha }
                        )
                    }
                }

                // Layer 4: Optical reticle, corner brackets, tensor grid ticks & scan sweep inside activeRect
                val accentColor = when {
                    !preprocessingPreview.isCroppedSquare -> CobaltBlue
                    easedMorphT >= 0.85f -> SuccessEmerald
                    else -> ElectricGold
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Subtle expand-in lock effect on reticle during Phase 1
                    val overscanExpand = (1f - reticleT) * 14.dp.toPx()
                    val frameRect = Rect(
                        left = (activeRect.left - overscanExpand).coerceAtLeast(2f),
                        top = (activeRect.top - overscanExpand).coerceAtLeast(2f),
                        right = (activeRect.right + overscanExpand).coerceAtMost(size.width - 2f),
                        bottom = (activeRect.bottom + overscanExpand).coerceAtMost(size.height - 2f)
                    )

                    // Thin dashed framing border
                    drawRect(
                        color = accentColor.copy(alpha = 0.85f),
                        topLeft = frameRect.topLeft,
                        size = frameRect.size,
                        style = Stroke(
                            width = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(8.dp.toPx(), 6.dp.toPx()),
                                phase = 0f
                            )
                        )
                    )

                    // Corner optical brackets
                    val bracketLen = min(frameRect.width, frameRect.height) * 0.16f
                    val strokePx = 3.dp.toPx()
                    drawCornerBrackets(
                        rect = frameRect,
                        bracketLen = bracketLen,
                        color = accentColor,
                        strokeWidth = strokePx
                    )

                    // Subtle 3x3 sampling grid once settling into final model input
                    val gridAlpha = ((easedMorphT - 0.65f) / 0.35f).coerceIn(0f, 1f) * 0.28f
                    if (gridAlpha > 0.01f) {
                        for (i in 1..2) {
                            val gx = frameRect.left + frameRect.width * (i / 3f)
                            val gy = frameRect.top + frameRect.height * (i / 3f)
                            drawLine(
                                color = Color.White.copy(alpha = gridAlpha),
                                start = Offset(gx, frameRect.top),
                                end = Offset(gx, frameRect.bottom),
                                strokeWidth = 1.dp.toPx()
                            )
                            drawLine(
                                color = Color.White.copy(alpha = gridAlpha),
                                start = Offset(frameRect.left, gy),
                                end = Offset(frameRect.right, gy),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }

                    // Active scan sweep confined strictly to the model input region
                    if (p >= 0.6f) {
                        val sweepAlpha = ((p - 0.6f) / 0.3f).coerceIn(0f, 1f)
                        val sweepY = frameRect.top + sweepFraction * frameRect.height
                        drawLine(
                            color = ElectricGold.copy(alpha = 0.9f * sweepAlpha),
                            start = Offset(frameRect.left + 3.dp.toPx(), sweepY),
                            end = Offset(frameRect.right - 3.dp.toPx(), sweepY),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Top HUD overlay inside viewfinder showing current stage badge & aspect mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val stageBadgeText = when {
                        p < 0.35f -> "Original • ${preprocessingPreview.sourceWidth}×${preprocessingPreview.sourceHeight}"
                        preprocessingPreview.isCroppedSquare && preprocessingPreview.isCenterCropped && p < 0.88f ->
                            "Center Crop • ${preprocessingPreview.cropFractionPercent}%"
                        preprocessingPreview.isCroppedSquare && p < 0.88f ->
                            "Resize • ${preprocessingPreview.targetWidth}×${preprocessingPreview.targetHeight}"
                        preprocessingPreview.isCroppedSquare ->
                            "${preprocessingPreview.engineLabel} • ${preprocessingPreview.targetWidth}×${preprocessingPreview.targetHeight}"
                        else ->
                            "${preprocessingPreview.engineLabel} • Full Frame"
                    }
                    val stageBadgeColor = when {
                        !preprocessingPreview.isCroppedSquare && p >= 0.35f -> CobaltBlue
                        p >= 0.88f -> SuccessEmerald
                        p >= 0.35f -> WildDexCrimson
                        else -> Color.Black.copy(alpha = 0.72f)
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = stageBadgeColor.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                    ) {
                        AnimatedContent(
                            targetState = stageBadgeText,
                            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                            label = "stageBadge"
                        ) { label ->
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (preprocessingPreview.isCroppedSquare) {
                                        Icons.Filled.CenterFocusStrong
                                    } else {
                                        Icons.Filled.CropFree
                                    },
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    val aspectPill = if (preprocessingPreview.isCroppedSquare && p >= 0.35f) {
                        "1:1 Tensor"
                    } else {
                        "Aspect Kept"
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = aspectPill,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            } else {
                // Fallback if previewBitmap is null
                AsyncImage(
                    model = photoUri,
                    contentDescription = "Photo being identified",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (preprocessingPreview != null) {
            PreprocessingStepperSummary(
                preview = preprocessingPreview,
                activeStep = activeStep
            )
        }
    }
}

@Composable
private fun PreprocessingStepperSummary(
    preview: VisionPreprocessingPreview,
    activeStep: Int
) {
    val steps = when {
        preview.isCroppedSquare && preview.isCenterCropped -> listOf(
            "1. Original",
            "2. Center Crop",
            "3. ${preview.targetWidth}×${preview.targetHeight} Input"
        )
        preview.isCroppedSquare -> listOf(
            "1. Original",
            "2. Keep 1:1 Frame",
            "3. ${preview.targetWidth}×${preview.targetHeight} Input"
        )
        else -> listOf(
            "1. Original",
            "2. Full Frame",
            "3. Model Input"
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("preprocessing_stage_caption"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { idx, label ->
            val isCurrent = idx == activeStep
            val isDone = idx < activeStep
            val bg = when {
                isCurrent -> WildDexCrimson.copy(alpha = 0.14f)
                isDone -> SuccessEmerald.copy(alpha = 0.12f)
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            val fg = when {
                isCurrent -> WildDexCrimson
                isDone -> SuccessEmerald
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                color = bg,
                border = if (isCurrent) BorderStroke(1.dp, WildDexCrimson.copy(alpha = 0.45f)) else null
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                )
            }
            if (idx < steps.lastIndex) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

private fun lerpRect(start: Rect, stop: Rect, fraction: Float): Rect {
    val t = fraction.coerceIn(0f, 1f)
    return Rect(
        left = start.left + (stop.left - start.left) * t,
        top = start.top + (stop.top - start.top) * t,
        right = start.right + (stop.right - start.right) * t,
        bottom = start.bottom + (stop.bottom - start.bottom) * t
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCornerBrackets(
    rect: Rect,
    bracketLen: Float,
    color: Color,
    strokeWidth: Float
) {
    // Top-left
    drawLine(color, rect.topLeft, Offset(rect.left + bracketLen, rect.top), strokeWidth, StrokeCap.Round)
    drawLine(color, rect.topLeft, Offset(rect.left, rect.top + bracketLen), strokeWidth, StrokeCap.Round)
    // Top-right
    drawLine(color, rect.topRight, Offset(rect.right - bracketLen, rect.top), strokeWidth, StrokeCap.Round)
    drawLine(color, rect.topRight, Offset(rect.right, rect.top + bracketLen), strokeWidth, StrokeCap.Round)
    // Bottom-left
    drawLine(color, rect.bottomLeft, Offset(rect.left + bracketLen, rect.bottom), strokeWidth, StrokeCap.Round)
    drawLine(color, rect.bottomLeft, Offset(rect.left, rect.bottom - bracketLen), strokeWidth, StrokeCap.Round)
    // Bottom-right
    drawLine(color, rect.bottomRight, Offset(rect.right - bracketLen, rect.bottom), strokeWidth, StrokeCap.Round)
    drawLine(color, rect.bottomRight, Offset(rect.right, rect.bottom - bracketLen), strokeWidth, StrokeCap.Round)
}
