package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ClassificationIndexPackagingTest {

    @Test
    fun `generated runtime asset matches pinned release version spec version and sha256`() {
        assertEquals("0.1.0", BuildConfig.CLASSIFICATION_INDEX_VERSION)
        assertEquals("3.0", BuildConfig.CLASSIFICATION_INDEX_SPEC_VERSION)
        assertEquals(
            "e8e2916e27c95fee2ff712f6e4cbc7f69f03ecbeef4642b3daa56882dad0472a",
            BuildConfig.CLASSIFICATION_INDEX_SHA256
        )
        assertEquals(
            "classification_index/wilddex_animal_dataset.json",
            BuildConfig.CLASSIFICATION_INDEX_ASSET_PATH
        )

        val context = ApplicationProvider.getApplicationContext<Context>()
        val bytes = context.assets.open(BuildConfig.CLASSIFICATION_INDEX_ASSET_PATH).use { it.readBytes() }
        assertTrue(bytes.isNotEmpty())

        val actualSha256 = MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
        assertEquals(BuildConfig.CLASSIFICATION_INDEX_SHA256, actualSha256)

        val root = Json.parseToJsonElement(bytes.decodeToString()).jsonObject
        val specVersion = root["metadata"]?.jsonObject?.get("spec_version")?.jsonPrimitive?.content
        assertEquals(BuildConfig.CLASSIFICATION_INDEX_SPEC_VERSION, specVersion)
    }
}
