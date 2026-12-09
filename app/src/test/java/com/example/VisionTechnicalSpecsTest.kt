package com.example

import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.VisionPackId
import com.example.data.ai.VisionTechnicalSpecsCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionTechnicalSpecsTest {

    @Test
    fun `observer specs omit unverified architecture dataset and format fields`() {
        val specs = VisionTechnicalSpecsCatalog.forModel(OfflineVisionModel.OBSERVER)
        assertNull(specs.architecture)
        assertNull(specs.trainingDataset)
        assertNull(specs.formatAndQuantization)
        assertEquals("Google (ML Kit)", specs.providerDeveloper)
        assertEquals("Google ML Kit Image Labeling (on-device)", specs.inferenceRuntime)
        assertEquals("Google ML Kit Terms of Service", specs.licenseName)
        assertEquals("https://developers.google.com/ml-kit/vision/image-labeling/android", specs.modelSourceUrl)
        assertEquals("https://developers.google.com/ml-kit/terms", specs.licenseUrl)
    }

    @Test
    fun `scout and ranger specs match their exact distributed MediaPipe EfficientNet-Lite artifacts`() {
        val scout = VisionTechnicalSpecsCatalog.forPack(VisionPackId.SCOUT_LITE0)
        assertEquals("EfficientNet-Lite0 (224 × 224 RGB)", scout.architecture)
        assertEquals("Google (TensorFlow / Google AI Edge MediaPipe)", scout.providerDeveloper)
        assertEquals("MediaPipe Tasks Vision (CPU)", scout.inferenceRuntime)
        assertEquals("ImageNet-1k (1,000 classes)", scout.trainingDataset)
        assertEquals("TensorFlow Lite – INT8", scout.formatAndQuantization)
        assertEquals("Apache License 2.0", scout.licenseName)
        assertEquals("https://ai.google.dev/edge/mediapipe/solutions/vision/image_classifier", scout.modelSourceUrl)
        assertEquals("https://www.apache.org/licenses/LICENSE-2.0", scout.licenseUrl)

        val ranger = VisionTechnicalSpecsCatalog.forPack(VisionPackId.RANGER_LITE2)
        assertEquals("EfficientNet-Lite2 (260 × 260 RGB)", ranger.architecture)
        assertEquals("Google (TensorFlow / Google AI Edge MediaPipe)", ranger.providerDeveloper)
        assertEquals("MediaPipe Tasks Vision (CPU)", ranger.inferenceRuntime)
        assertEquals("ImageNet-1k (1,000 classes)", ranger.trainingDataset)
        assertEquals("TensorFlow Lite – INT8", ranger.formatAndQuantization)
        assertEquals("Apache License 2.0", ranger.licenseName)
        assertEquals("https://ai.google.dev/edge/mediapipe/solutions/vision/image_classifier", ranger.modelSourceUrl)
        assertEquals("https://www.apache.org/licenses/LICENSE-2.0", ranger.licenseUrl)
    }

    @Test
    fun `technical specs never expose internal pack IDs or model filenames`() {
        val allSpecs = OfflineVisionModel.orderedModels.map { VisionTechnicalSpecsCatalog.forModel(it) }
        val forbiddenTokens = listOf("SCOUT_LITE0", "RANGER_LITE2", "scout_lite0", "ranger_lite2", ".tflite")
        allSpecs.forEach { specs ->
            val fields = listOfNotNull(
                specs.architecture,
                specs.providerDeveloper,
                specs.inferenceRuntime,
                specs.trainingDataset,
                specs.formatAndQuantization,
                specs.licenseName,
                specs.modelSourceLabel,
                specs.modelSourceUrl,
                specs.licenseLinkLabel,
                specs.licenseUrl
            )
            fields.forEach { value ->
                assertNotNull(value)
                forbiddenTokens.forEach { token ->
                    assertFalse("Unexpected internal token '$token' in '$value'", value.contains(token, ignoreCase = true))
                }
            }
            specs.modelSourceUrl?.let { assertTrue(it.startsWith("https://")) }
            specs.licenseUrl?.let { assertTrue(it.startsWith("https://")) }
        }
    }
}
