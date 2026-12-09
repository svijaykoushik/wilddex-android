package com.example

import com.example.data.ai.VisionImagePreprocessor
import com.example.data.ai.VisionPackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionImageCropMathTest {

    @Test
    fun `scout and ranger crop fractions match EfficientNet-Lite evaluation padding`() {
        assertEquals(224, VisionPackId.SCOUT_LITE0.inputSizePx)
        assertEquals(224f / 256f, VisionPackId.SCOUT_LITE0.cropFraction, 0.0001f)

        assertEquals(260, VisionPackId.RANGER_LITE2.inputSizePx)
        assertEquals(260f / 292f, VisionPackId.RANGER_LITE2.cropFraction, 0.0001f)
    }

    @Test
    fun `center crop bounds produce centered 1 to 1 squares for landscape, portrait, and square inputs`() {
        val landscapeScout = VisionImagePreprocessor.computeCenterCropBounds(
            sourceWidth = 1024,
            sourceHeight = 576,
            cropFraction = VisionPackId.SCOUT_LITE0.cropFraction
        )
        assertEquals(504, landscapeScout.width)
        assertEquals(504, landscapeScout.height)
        assertEquals(260, landscapeScout.left)
        assertEquals(36, landscapeScout.top)
        assertEquals(764, landscapeScout.right)
        assertEquals(540, landscapeScout.bottom)

        val portraitRanger = VisionImagePreprocessor.computeCenterCropBounds(
            sourceWidth = 576,
            sourceHeight = 1024,
            cropFraction = VisionPackId.RANGER_LITE2.cropFraction
        )
        assertEquals(513, portraitRanger.width)
        assertEquals(513, portraitRanger.height)
        assertEquals(31, portraitRanger.left)
        assertEquals(255, portraitRanger.top)
        assertEquals(544, portraitRanger.right)
        assertEquals(768, portraitRanger.bottom)

        val squareScout = VisionImagePreprocessor.computeCenterCropBounds(
            sourceWidth = 512,
            sourceHeight = 512,
            cropFraction = VisionPackId.SCOUT_LITE0.cropFraction
        )
        assertEquals(512, squareScout.width)
        assertEquals(512, squareScout.height)
        assertEquals(0, squareScout.left)
        assertEquals(0, squareScout.top)
        assertEquals(512, squareScout.right)
        assertEquals(512, squareScout.bottom)

        val nearSquareRanger = VisionImagePreprocessor.computeCenterCropBounds(
            sourceWidth = 504,
            sourceHeight = 500,
            cropFraction = VisionPackId.RANGER_LITE2.cropFraction
        )
        assertEquals(504, nearSquareRanger.width)
        assertEquals(500, nearSquareRanger.height)
        assertEquals(0, nearSquareRanger.left)
        assertEquals(0, nearSquareRanger.top)
    }

    @Test
    fun `proportional scaling preserves aspect ratio at 1024px cap and never upscales`() {
        val (wideW, wideH) = VisionImagePreprocessor.computeProportionalDimensions(2400, 1350)
        assertEquals(1024, wideW)
        assertEquals(576, wideH)
        assertTrue(wideH >= VisionPackId.RANGER_LITE2.inputSizePx)

        val (tallW, tallH) = VisionImagePreprocessor.computeProportionalDimensions(1500, 3000)
        assertEquals(512, tallW)
        assertEquals(1024, tallH)

        val (smallW, smallH) = VisionImagePreprocessor.computeProportionalDimensions(640, 480)
        assertEquals(640, smallW)
        assertEquals(480, smallH)
    }
}
