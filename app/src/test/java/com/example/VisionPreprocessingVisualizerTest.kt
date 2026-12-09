package com.example

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.VisionCatalogState
import com.example.data.ai.VisionImagePreprocessor
import com.example.data.models.ShortcutPreferences
import com.example.ui.screens.ScannerScreen
import com.example.ui.theme.AppTheme
import com.example.ui.viewmodel.ScannerUiState
import com.example.ui.viewmodel.UiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VisionPreprocessingVisualizerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `identifying state renders Scout center-crop preprocessing visualizer and stepper`() {
        val source = Bitmap.createBitmap(1024, 576, Bitmap.Config.ARGB_8888)
        val preview = VisionImagePreprocessor.createPreview(
            source = source,
            activeModel = OfflineVisionModel.SCOUT_LITE0,
            isOnlineExpert = false
        )

        composeTestRule.setContent {
            AppTheme {
                ScannerScreen(
                    scannerState = ScannerUiState.Identifying(
                        photoUri = "content://test/fox.jpg",
                        previewBitmap = source,
                        stageLabel = "Scanning locally with Scout Vision Pack...",
                        preprocessingPreview = preview
                    ),
                    visionCatalogState = VisionCatalogState(),
                    creaturesState = UiState.Success(emptyList()),
                    shortcutPrefs = ShortcutPreferences(),
                    caughtCount = 0,
                    onPickPhotoResult = {},
                    onRetryLastPhoto = {},
                    onConsentOnlineScan = {},
                    onCancelScan = {},
                    onDismissError = {},
                    onTrySample = {},
                    onCreatureClick = {},
                    onToggleScannerTips = {},
                    onOpenOfflineEngineSettings = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vision_preprocessing_visualizer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("preprocessing_stage_caption").assertIsDisplayed()
        composeTestRule.onNodeWithText("2. Center Crop").assertIsDisplayed()
        composeTestRule.onNodeWithText("3. 224×224 Input").assertIsDisplayed()
        composeTestRule.onNodeWithText("Showing what", substring = true).assertDoesNotExist()
    }

    @Test
    fun `identifying state renders Observer full-frame visualizer without crop`() {
        val source = Bitmap.createBitmap(1024, 576, Bitmap.Config.ARGB_8888)
        val preview = VisionImagePreprocessor.createPreview(
            source = source,
            activeModel = OfflineVisionModel.OBSERVER,
            isOnlineExpert = false
        )

        composeTestRule.setContent {
            AppTheme {
                ScannerScreen(
                    scannerState = ScannerUiState.Identifying(
                        photoUri = "content://test/fox.jpg",
                        previewBitmap = source,
                        stageLabel = "Scanning locally with Observer...",
                        preprocessingPreview = preview
                    ),
                    visionCatalogState = VisionCatalogState(),
                    creaturesState = UiState.Success(emptyList()),
                    shortcutPrefs = ShortcutPreferences(),
                    caughtCount = 0,
                    onPickPhotoResult = {},
                    onRetryLastPhoto = {},
                    onConsentOnlineScan = {},
                    onCancelScan = {},
                    onDismissError = {},
                    onTrySample = {},
                    onCreatureClick = {},
                    onToggleScannerTips = {},
                    onOpenOfflineEngineSettings = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vision_preprocessing_visualizer").assertIsDisplayed()
        composeTestRule.onNodeWithText("2. Full Frame").assertIsDisplayed()
        composeTestRule.onNodeWithText("Showing what", substring = true).assertDoesNotExist()
    }

    @Test
    fun `identifying state with 1 to 1 square image skips center crop for Scout`() {
        val source = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val preview = VisionImagePreprocessor.createPreview(
            source = source,
            activeModel = OfflineVisionModel.SCOUT_LITE0,
            isOnlineExpert = false
        )

        composeTestRule.setContent {
            AppTheme {
                ScannerScreen(
                    scannerState = ScannerUiState.Identifying(
                        photoUri = "content://test/square_fox.jpg",
                        previewBitmap = source,
                        stageLabel = "Scanning locally with Scout Vision Pack...",
                        preprocessingPreview = preview
                    ),
                    visionCatalogState = VisionCatalogState(),
                    creaturesState = UiState.Success(emptyList()),
                    shortcutPrefs = ShortcutPreferences(),
                    caughtCount = 0,
                    onPickPhotoResult = {},
                    onRetryLastPhoto = {},
                    onConsentOnlineScan = {},
                    onCancelScan = {},
                    onDismissError = {},
                    onTrySample = {},
                    onCreatureClick = {},
                    onToggleScannerTips = {},
                    onOpenOfflineEngineSettings = {},
                    onOpenSettings = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vision_preprocessing_visualizer").assertIsDisplayed()
        composeTestRule.onNodeWithText("2. Keep 1:1 Frame").assertIsDisplayed()
        composeTestRule.onNodeWithText("3. 224×224 Input").assertIsDisplayed()
    }
}
