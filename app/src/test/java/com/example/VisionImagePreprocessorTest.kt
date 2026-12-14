package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.OfflineVisionPackManager
import com.example.data.ai.VisionImagePreprocessor
import com.example.data.ai.VisionPackId
import com.example.data.ai.WildlifeAiService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VisionImagePreprocessorTest {

    @Test
    fun `pack specs declare EfficientNet-Lite evaluation crop fractions`() {
        assertEquals(224, VisionPackId.SCOUT_LITE0.inputSizePx)
        assertEquals(224f / 256f, VisionPackId.SCOUT_LITE0.cropFraction, 0.0001f)

        assertEquals(260, VisionPackId.RANGER_LITE2.inputSizePx)
        assertEquals(260f / 292f, VisionPackId.RANGER_LITE2.cropFraction, 0.0001f)
    }

    @Test
    fun `center crop rect preserves 1 to 1 aspect ratio across landscape, portrait, square, and small inputs`() {
        val landscapeScout = VisionImagePreprocessor.computeCenterCropRect(
            sourceWidth = 1024,
            sourceHeight = 576,
            cropFraction = VisionPackId.SCOUT_LITE0.cropFraction
        )
        assertEquals(landscapeScout.width(), landscapeScout.height())
        assertEquals(504, landscapeScout.width())
        assertEquals(260, landscapeScout.left)
        assertEquals(36, landscapeScout.top)

        val portraitRanger = VisionImagePreprocessor.computeCenterCropRect(
            sourceWidth = 576,
            sourceHeight = 1024,
            cropFraction = VisionPackId.RANGER_LITE2.cropFraction
        )
        assertEquals(portraitRanger.width(), portraitRanger.height())
        assertEquals(513, portraitRanger.width())
        assertEquals(31, portraitRanger.left)
        assertEquals(255, portraitRanger.top)

        val squareScout = VisionImagePreprocessor.computeCenterCropRect(
            sourceWidth = 512,
            sourceHeight = 512,
            cropFraction = VisionPackId.SCOUT_LITE0.cropFraction
        )
        assertEquals(512, squareScout.width())
        assertEquals(512, squareScout.height())
        assertEquals(0, squareScout.left)
        assertEquals(0, squareScout.top)

        val small = VisionImagePreprocessor.computeCenterCropRect(
            sourceWidth = 64,
            sourceHeight = 64,
            cropFraction = VisionPackId.SCOUT_LITE0.cropFraction
        )
        assertEquals(64, small.width())
        assertEquals(64, small.height())
        assertEquals(0, small.left)
        assertEquals(0, small.top)
    }

    @Test
    fun `prepareLiteRtInput preserves full frame without cropping when source matches 1 to 1 aspect ratio`() {
        val source = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply {
            val canvas = Canvas(this)
            canvas.drawColor(Color.MAGENTA)
        }
        val prepared = VisionImagePreprocessor.prepareLiteRtInput(source, VisionPackId.SCOUT_LITE0)
        assertFalse(prepared.wasCenterCropped)
        assertEquals(0, prepared.cropRect.left)
        assertEquals(0, prepared.cropRect.top)
        assertEquals(512, prepared.cropRect.width())
        assertEquals(512, prepared.cropRect.height())
        assertEquals(224, prepared.bitmap.width)
        assertEquals(224, prepared.bitmap.height)
        assertEquals(Color.MAGENTA, prepared.bitmap.getPixel(0, 0))
        prepared.bitmap.recycle()
        source.recycle()
    }

    @Test
    fun `prepareLiteRtInput center crops landscape photo without side border distortion`() {
        // 1024x576 landscape: outer left/right wings are BLUE, central 504x504 square is RED
        val source = Bitmap.createBitmap(1024, 576, Bitmap.Config.ARGB_8888).apply {
            val canvas = Canvas(this)
            canvas.drawColor(Color.BLUE)
            val paint = Paint().apply { color = Color.RED }
            canvas.drawRect(260f, 36f, 764f, 540f, paint)
        }

        val scoutInput = VisionImagePreprocessor.prepareLiteRtInput(source, VisionPackId.SCOUT_LITE0)
        assertEquals(224, scoutInput.bitmap.width)
        assertEquals(224, scoutInput.bitmap.height)
        assertEquals(Bitmap.Config.ARGB_8888, scoutInput.bitmap.config)
        assertFalse(source.isRecycled)

        // All corners and center of Scout's tensor must come from the centered RED region, never BLUE wings
        assertEquals(Color.RED, scoutInput.bitmap.getPixel(0, 0))
        assertEquals(Color.RED, scoutInput.bitmap.getPixel(223, 223))
        assertEquals(Color.RED, scoutInput.bitmap.getPixel(112, 112))
        scoutInput.bitmap.recycle()

        val rangerInput = VisionImagePreprocessor.prepareLiteRtInput(source, VisionPackId.RANGER_LITE2)
        assertEquals(260, rangerInput.bitmap.width)
        assertEquals(260, rangerInput.bitmap.height)
        assertEquals(Bitmap.Config.ARGB_8888, rangerInput.bitmap.config)
        assertEquals(Color.RED, rangerInput.bitmap.getPixel(130, 130))
        rangerInput.bitmap.recycle()
        source.recycle()
    }

    @Test
    fun `prepareLiteRtInput center crops portrait photo and handles RGB_565 safely without recycling source`() {
        val source = Bitmap.createBitmap(576, 1024, Bitmap.Config.RGB_565).apply {
            val canvas = Canvas(this)
            canvas.drawColor(Color.GREEN)
            val paint = Paint().apply { color = Color.YELLOW }
            canvas.drawRect(31f, 255f, 544f, 768f, paint)
        }

        val rangerInput = VisionImagePreprocessor.prepareLiteRtInput(source, VisionPackId.RANGER_LITE2)
        assertEquals(260, rangerInput.bitmap.width)
        assertEquals(260, rangerInput.bitmap.height)
        assertEquals(Bitmap.Config.ARGB_8888, rangerInput.bitmap.config)
        assertFalse(source.isRecycled)

        // Center and inner corners should be YELLOW from the vertical center crop
        assertEquals(Color.YELLOW, rangerInput.bitmap.getPixel(130, 130))
        assertEquals(Color.YELLOW, rangerInput.bitmap.getPixel(2, 2))
        assertEquals(Color.YELLOW, rangerInput.bitmap.getPixel(257, 257))

        rangerInput.bitmap.recycle()
        source.recycle()
    }

    @Test
    fun `scaleProportionallyToMaxSide preserves aspect ratio and avoids upscaling`() {
        val wide = Bitmap.createBitmap(2400, 1200, Bitmap.Config.ARGB_8888)
        val scaledWide = VisionImagePreprocessor.scaleProportionallyToMaxSide(wide, maxSidePx = 1024)
        assertEquals(1024, scaledWide.width)
        assertEquals(512, scaledWide.height)
        assertEquals(Bitmap.Config.ARGB_8888, scaledWide.config)
        assertFalse(wide.isRecycled)
        scaledWide.recycle()
        wide.recycle()

        val small = Bitmap.createBitmap(480, 320, Bitmap.Config.RGB_565)
        val keptSmall = VisionImagePreprocessor.scaleProportionallyToMaxSide(small, maxSidePx = 1024)
        assertEquals(480, keptSmall.width)
        assertEquals(320, keptSmall.height)
        assertEquals(Bitmap.Config.ARGB_8888, keptSmall.config)
        assertFalse(small.isRecycled)
        keptSmall.recycle()
        small.recycle()
    }

    @Test
    fun `decodeScaledBitmap uses 1024px cap by default and preserves landscape aspect ratio`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = OfflineVisionPackManager(context)
        val service = WildlifeAiService(context, manager)

        val tempFile = File(context.cacheDir, "wide_test_photo.jpg")
        val raw = Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888)
        FileOutputStream(tempFile).use { out ->
            raw.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        raw.recycle()

        try {
            val decoded = service.decodeScaledBitmap(context, Uri.fromFile(tempFile))
            assertNotNull(decoded)
            assertEquals(1024, decoded!!.width)
            assertEquals(576, decoded.height)
            assertEquals(Bitmap.Config.ARGB_8888, decoded.config)
            assertTrue(decoded.height >= VisionPackId.RANGER_LITE2.inputSizePx)
            decoded.recycle()
        } finally {
            tempFile.delete()
            service.close()
        }
    }
}
