package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.VisionCatalogState
import com.example.data.ai.VisionPackId
import com.example.data.ai.VisionPackState
import com.example.data.models.ShortcutPreferences
import com.example.ui.components.ContextualAuthPromptDialog
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.theme.AppTheme
import com.example.ui.viewmodel.AuthPromptRequest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsAuthUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `signed-out settings displays Guest Explorer card, sign-in download CTA, and allows equipping installed packs`() {
        var signInClicks = 0
        var downloadClicks = 0
        var equippedModel: OfflineVisionModel? = null

        composeTestRule.setContent {
            AppTheme {
                SettingsBottomSheet(
                    trainerEmail = null,
                    isSignedIn = false,
                    currentPrefs = ShortcutPreferences(),
                    visionCatalogState = VisionCatalogState(
                        packs = mapOf(
                            VisionPackId.SCOUT_LITE0 to VisionPackState.Ready(
                                modelPath = "/tmp/scout.tflite",
                                sizeBytes = 5_400_000L
                            ),
                            VisionPackId.RANGER_LITE2 to VisionPackState.NotInstalled
                        ),
                        activePackId = null,
                        activeModel = OfflineVisionModel.OBSERVER
                    ),
                    debugModeEnabled = false,
                    scanTraceLogs = emptyList(),
                    onUpdateShortcutPrefs = { _, _, _ -> },
                    onDownloadVisionPack = { downloadClicks++ },
                    onCancelVisionDownload = {},
                    onSelectActiveModel = { equippedModel = it },
                    onDeleteVisionPack = {},
                    onRunDeviceBenchmark = {},
                    onClearLegacyGemmaStorage = {},
                    onToggleDebugMode = {},
                    onClearScanTraceLogs = {},
                    onScanLogsCopied = {},
                    onSignOutConfirmed = {},
                    onSignInRequested = { signInClicks++ },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Guest Explorer (On-Device)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sign_out_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_sign_in_button").performClick()
        assertEquals(1, signInClicks)

        // Already-installed Scout remains equippable & removable without signing in
        composeTestRule.onNodeWithTag("equip_vision_pack_scout_lite0").performScrollTo().performClick()
        assertEquals(OfflineVisionModel.SCOUT_LITE0, equippedModel)

        // Uninstalled Ranger clearly indicates sign-in requirement for download
        composeTestRule.onNodeWithTag("vision_pack_auth_note_ranger_lite2").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_vision_pack_ranger_lite2").performScrollTo().performClick()
        assertEquals(1, downloadClicks)
    }

    @Test
    fun `contextual auth prompt dialog supports first sighting and download gating actions`() {
        var confirmCount = 0
        var dismissCount = 0

        composeTestRule.setContent {
            AppTheme {
                ContextualAuthPromptDialog(
                    request = AuthPromptRequest.FirstSightingBackup("Red Fox"),
                    onConfirmSignIn = { confirmCount++ },
                    onDismiss = { dismissCount++ }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Red Fox", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("prompt_sign_in_button").performClick()
        composeTestRule.onNodeWithTag("prompt_not_now_button").performClick()
        assertEquals(1, confirmCount)
        assertEquals(1, dismissCount)
    }
}
