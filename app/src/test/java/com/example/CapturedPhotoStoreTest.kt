package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.util.CapturedPhotoStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.max

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CapturedPhotoStoreTest {

    @Test
    fun `persistCapturedPhoto caps resolution and byte budget for local and cloud storage`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val largeBitmap = Bitmap.createBitmap(2400, 1600, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(200, 90, 40))
        }

        val persisted = CapturedPhotoStore.persistCapturedPhoto(context, largeBitmap)

        assertNotNull(persisted.localUri)
        val localFile = CapturedPhotoStore.resolveLocalPhotoFile(persisted.localUri)
        assertNotNull(localFile)
        assertTrue(localFile!!.exists() && localFile.length() > 0L)

        val localDecoded = BitmapFactory.decodeFile(localFile.absolutePath)
        assertNotNull(localDecoded)
        assertTrue(max(localDecoded.width, localDecoded.height) <= CapturedPhotoStore.MAX_LOCAL_SIDE_PX)
        assertEquals(640, localDecoded.width)
        assertEquals(427, localDecoded.height)

        assertNotNull(persisted.photoDataBase64)
        assertTrue(persisted.photoDataBase64!!.length <= CapturedPhotoStore.MAX_CLOUD_BASE64_CHARS)

        val cloudBytes = CapturedPhotoStore.decodePhotoData(persisted.photoDataBase64)
        assertNotNull(cloudBytes)
        assertTrue(cloudBytes!!.size <= CapturedPhotoStore.MAX_CLOUD_JPEG_BYTES)

        val cloudDecoded = BitmapFactory.decodeByteArray(cloudBytes, 0, cloudBytes.size)
        assertNotNull(cloudDecoded)
        assertTrue(max(cloudDecoded.width, cloudDecoded.height) <= CapturedPhotoStore.MAX_CLOUD_SIDE_PX)
        assertEquals(480, cloudDecoded.width)
        assertEquals(320, cloudDecoded.height)

        localDecoded.recycle()
        cloudDecoded.recycle()
        largeBitmap.recycle()
    }

    @Test
    fun `persistLocalPhotoOnly and lazy cloud encoding round-trip cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bitmap = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(40, 140, 210))
        }

        val localUri = CapturedPhotoStore.persistLocalPhotoOnly(context, bitmap)
        assertNotNull(localUri)
        assertNotNull(CapturedPhotoStore.resolveLocalPhotoFile(localUri))

        val encoded = CapturedPhotoStore.encodeCloudBase64FromLocalUri(localUri)
        assertNotNull(encoded)
        assertTrue(encoded!!.length <= CapturedPhotoStore.MAX_CLOUD_BASE64_CHARS)

        val materializedUri = CapturedPhotoStore.materializeCloudPhotoToLocalFile(context, encoded)
        assertNotNull(materializedUri)
        val materializedFile = CapturedPhotoStore.resolveLocalPhotoFile(materializedUri)
        assertNotNull(materializedFile)
        assertTrue(materializedFile!!.exists() && materializedFile.length() > 0L)

        bitmap.recycle()
    }
}
