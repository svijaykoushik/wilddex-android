package com.example.data.ai

import android.graphics.Bitmap
import android.graphics.Rect
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class VisionPreprocessingPreview(
    val engineLabel: String,
    val isCroppedSquare: Boolean,
    val isCenterCropped: Boolean,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val cropLeft: Int,
    val cropTop: Int,
    val cropRight: Int,
    val cropBottom: Int,
    val targetWidth: Int,
    val targetHeight: Int,
    val cropFractionPercent: Int,
    val modelInputBitmap: Bitmap?
)

internal data class CropBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

internal data class PreparedLiteRtInput(
    val bitmap: Bitmap,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val cropRect: Rect,
    val targetSizePx: Int,
    val wasCenterCropped: Boolean
)

internal object VisionImagePreprocessor {
    const val SCAN_MAX_SIDE_PX = 1024
    private const val SQUARE_ASPECT_TOLERANCE = 1.02f

    fun matchesExpectedAspectRatio(sourceWidth: Int, sourceHeight: Int): Boolean {
        if (sourceWidth <= 0 || sourceHeight <= 0) return false
        val ratio = max(sourceWidth, sourceHeight).toFloat() / min(sourceWidth, sourceHeight).toFloat()
        return ratio <= SQUARE_ASPECT_TOLERANCE
    }

    fun createPreview(
        source: Bitmap,
        activeModel: OfflineVisionModel,
        isOnlineExpert: Boolean = false
    ): VisionPreprocessingPreview {
        if (isOnlineExpert || activeModel.packId == null) {
            return VisionPreprocessingPreview(
                engineLabel = if (isOnlineExpert) "Online Expert" else activeModel.shortBadgeLabel,
                isCroppedSquare = false,
                isCenterCropped = false,
                sourceWidth = source.width,
                sourceHeight = source.height,
                cropLeft = 0,
                cropTop = 0,
                cropRight = source.width,
                cropBottom = source.height,
                targetWidth = source.width,
                targetHeight = source.height,
                cropFractionPercent = 100,
                modelInputBitmap = source
            )
        }
        val packId = activeModel.packId!!
        val prepared = prepareLiteRtInput(source, packId)
        return VisionPreprocessingPreview(
            engineLabel = activeModel.shortBadgeLabel,
            isCroppedSquare = true,
            isCenterCropped = prepared.wasCenterCropped,
            sourceWidth = prepared.sourceWidth,
            sourceHeight = prepared.sourceHeight,
            cropLeft = prepared.cropRect.left,
            cropTop = prepared.cropRect.top,
            cropRight = prepared.cropRect.right,
            cropBottom = prepared.cropRect.bottom,
            targetWidth = prepared.targetSizePx,
            targetHeight = prepared.targetSizePx,
            cropFractionPercent = if (prepared.wasCenterCropped) {
                (packId.cropFraction * 100f).roundToInt()
            } else {
                100
            },
            modelInputBitmap = prepared.bitmap
        )
    }

    fun computeCenterCropBounds(
        sourceWidth: Int,
        sourceHeight: Int,
        cropFraction: Float
    ): CropBounds {
        require(sourceWidth > 0 && sourceHeight > 0) {
            "Invalid source dimensions: ${sourceWidth}x$sourceHeight"
        }
        if (matchesExpectedAspectRatio(sourceWidth, sourceHeight)) {
            return CropBounds(left = 0, top = 0, right = sourceWidth, bottom = sourceHeight)
        }
        val clampedFraction = cropFraction.coerceIn(0.05f, 1.0f)
        val shortestSide = min(sourceWidth, sourceHeight)
        val cropSide = (shortestSide * clampedFraction).roundToInt().coerceIn(1, shortestSide)
        val left = ((sourceWidth - cropSide) / 2).coerceIn(0, sourceWidth - cropSide)
        val top = ((sourceHeight - cropSide) / 2).coerceIn(0, sourceHeight - cropSide)
        return CropBounds(left = left, top = top, right = left + cropSide, bottom = top + cropSide)
    }

    fun computeCenterCropRect(
        sourceWidth: Int,
        sourceHeight: Int,
        cropFraction: Float
    ): Rect {
        val bounds = computeCenterCropBounds(sourceWidth, sourceHeight, cropFraction)
        return Rect(bounds.left, bounds.top, bounds.right, bounds.bottom)
    }

    fun computeProportionalDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        maxSidePx: Int = SCAN_MAX_SIDE_PX
    ): Pair<Int, Int> {
        require(sourceWidth > 0 && sourceHeight > 0) {
            "Invalid source dimensions: ${sourceWidth}x$sourceHeight"
        }
        require(maxSidePx > 0) { "maxSidePx must be positive: $maxSidePx" }
        val longest = max(sourceWidth, sourceHeight)
        if (longest <= maxSidePx) return sourceWidth to sourceHeight
        val scale = maxSidePx.toFloat() / longest.toFloat()
        val targetW = (sourceWidth * scale).roundToInt().coerceAtLeast(1)
        val targetH = (sourceHeight * scale).roundToInt().coerceAtLeast(1)
        return targetW to targetH
    }

    fun prepareLiteRtInput(
        source: Bitmap,
        packSpec: VisionPackId
    ): PreparedLiteRtInput = prepareSquareCenterCrop(
        source = source,
        targetSizePx = packSpec.inputSizePx,
        cropFraction = packSpec.cropFraction
    )

    fun prepareSquareCenterCrop(
        source: Bitmap,
        targetSizePx: Int,
        cropFraction: Float
    ): PreparedLiteRtInput {
        require(targetSizePx > 0) { "targetSizePx must be positive: $targetSizePx" }

        val workingSource = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val cropRect = computeCenterCropRect(
            sourceWidth = workingSource.width,
            sourceHeight = workingSource.height,
            cropFraction = cropFraction
        )

        val wasCenterCropped = !(cropRect.left == 0 &&
            cropRect.top == 0 &&
            cropRect.width() == workingSource.width &&
            cropRect.height() == workingSource.height)

        val cropped = if (!wasCenterCropped) {
            workingSource
        } else {
            Bitmap.createBitmap(
                workingSource,
                cropRect.left,
                cropRect.top,
                cropRect.width(),
                cropRect.height()
            )
        }

        val scaled = if (cropped.width == targetSizePx && cropped.height == targetSizePx) {
            cropped
        } else {
            Bitmap.createScaledBitmap(cropped, targetSizePx, targetSizePx, true)
        }

        val finalBitmap = if (scaled.config == Bitmap.Config.ARGB_8888) {
            scaled
        } else {
            scaled.copy(Bitmap.Config.ARGB_8888, false)
        }

        if (workingSource !== source && workingSource !== finalBitmap) {
            workingSource.recycle()
        }
        if (cropped !== source && cropped !== workingSource && cropped !== finalBitmap) {
            cropped.recycle()
        }
        if (scaled !== source && scaled !== workingSource && scaled !== cropped && scaled !== finalBitmap) {
            scaled.recycle()
        }

        return PreparedLiteRtInput(
            bitmap = finalBitmap,
            sourceWidth = source.width,
            sourceHeight = source.height,
            cropRect = cropRect,
            targetSizePx = targetSizePx,
            wasCenterCropped = wasCenterCropped
        )
    }

    fun scaleProportionallyToMaxSide(
        source: Bitmap,
        maxSidePx: Int = SCAN_MAX_SIDE_PX,
        recycleSourceIfReplaced: Boolean = false
    ): Bitmap {
        val (targetW, targetH) = computeProportionalDimensions(
            sourceWidth = source.width,
            sourceHeight = source.height,
            maxSidePx = maxSidePx
        )
        val scaled = if (targetW != source.width || targetH != source.height) {
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        } else {
            source
        }

        val finalBitmap = if (scaled.config == Bitmap.Config.ARGB_8888) {
            scaled
        } else {
            scaled.copy(Bitmap.Config.ARGB_8888, false)
        }

        if (scaled !== source && scaled !== finalBitmap) {
            scaled.recycle()
        }
        if (recycleSourceIfReplaced && finalBitmap !== source) {
            source.recycle()
        }
        return finalBitmap
    }
}
