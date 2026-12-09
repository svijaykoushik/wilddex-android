package com.example.data.ai

import androidx.compose.runtime.Immutable

@Immutable
data class VisionTechnicalSpecs(
    val architecture: String? = null,
    val providerDeveloper: String? = null,
    val inferenceRuntime: String? = null,
    val trainingDataset: String? = null,
    val formatAndQuantization: String? = null,
    val licenseName: String? = null,
    val modelSourceLabel: String? = null,
    val modelSourceUrl: String? = null,
    val licenseLinkLabel: String? = null,
    val licenseUrl: String? = null
)

object VisionTechnicalSpecsCatalog {
    val observer = VisionTechnicalSpecs(
        architecture = null,
        providerDeveloper = "Google (ML Kit)",
        inferenceRuntime = "Google ML Kit Image Labeling (on-device)",
        trainingDataset = null,
        formatAndQuantization = null,
        licenseName = "Google ML Kit Terms of Service",
        modelSourceLabel = "ML Kit Image Labeling",
        modelSourceUrl = "https://developers.google.com/ml-kit/vision/image-labeling/android",
        licenseLinkLabel = "ML Kit Terms of Service",
        licenseUrl = "https://developers.google.com/ml-kit/terms"
    )

    val scout = VisionTechnicalSpecs(
        architecture = "EfficientNet-Lite0 (224 × 224 RGB)",
        providerDeveloper = "Google (TensorFlow / Google AI Edge MediaPipe)",
        inferenceRuntime = "MediaPipe Tasks Vision (CPU)",
        trainingDataset = "ImageNet-1k (1,000 classes)",
        formatAndQuantization = "TensorFlow Lite – INT8",
        licenseName = "Apache License 2.0",
        modelSourceLabel = "MediaPipe Image Classifier Models",
        modelSourceUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/image_classifier",
        licenseLinkLabel = "Apache License 2.0",
        licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0"
    )

    val ranger = VisionTechnicalSpecs(
        architecture = "EfficientNet-Lite2 (260 × 260 RGB)",
        providerDeveloper = "Google (TensorFlow / Google AI Edge MediaPipe)",
        inferenceRuntime = "MediaPipe Tasks Vision (CPU)",
        trainingDataset = "ImageNet-1k (1,000 classes)",
        formatAndQuantization = "TensorFlow Lite – INT8",
        licenseName = "Apache License 2.0",
        modelSourceLabel = "MediaPipe Image Classifier Models",
        modelSourceUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/image_classifier",
        licenseLinkLabel = "Apache License 2.0",
        licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0"
    )

    fun forModel(model: OfflineVisionModel): VisionTechnicalSpecs = when (model) {
        OfflineVisionModel.OBSERVER -> observer
        OfflineVisionModel.SCOUT_LITE0 -> scout
        OfflineVisionModel.RANGER_LITE2 -> ranger
    }

    fun forPack(packId: VisionPackId): VisionTechnicalSpecs = when (packId) {
        VisionPackId.SCOUT_LITE0 -> scout
        VisionPackId.RANGER_LITE2 -> ranger
    }
}
