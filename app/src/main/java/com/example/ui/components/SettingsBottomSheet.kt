package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CatchingPokemon
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.AppConfig
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.ScanTraceEntry
import com.example.data.ai.VisionCatalogState
import com.example.data.ai.VisionPackId
import com.example.data.ai.VisionPackState
import com.example.data.models.ShortcutPreferences
import com.example.ui.theme.DangerRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    trainerEmail: String?,
    currentPrefs: ShortcutPreferences,
    visionCatalogState: VisionCatalogState,
    debugModeEnabled: Boolean,
    scanTraceLogs: List<ScanTraceEntry>,
    onUpdateShortcutPrefs: (List<String>, Boolean, Boolean) -> Unit,
    onDownloadVisionPack: (VisionPackId) -> Unit,
    onCancelVisionDownload: (VisionPackId) -> Unit,
    onSelectActiveModel: (OfflineVisionModel) -> Unit,
    onDeleteVisionPack: (VisionPackId) -> Unit,
    onRunDeviceBenchmark: () -> Unit,
    onClearLegacyGemmaStorage: () -> Unit,
    onToggleDebugMode: (Boolean) -> Unit,
    onClearScanTraceLogs: () -> Unit,
    onScanLogsCopied: () -> Unit,
    onSignOutConfirmed: () -> Unit,
    onDismiss: () -> Unit,
    isSignedIn: Boolean = !trainerEmail.isNullOrBlank(),
    isSignInInProgress: Boolean = false,
    onSignInRequested: () -> Unit = {}
) {
    val selectedKeys = currentPrefs.pinnedShortcuts
    var showTips by remember(currentPrefs) {
        mutableStateOf(currentPrefs.showScannerTips)
    }
    var autoSave by remember(currentPrefs) {
        mutableStateOf(currentPrefs.autoSaveScans)
    }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var pendingDeletePack by remember { mutableStateOf<VisionPackId?>(null) }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign Out of ${AppConfig.APP_NAME}?") },
            text = {
                Text("Your synced creatures stay safely backed up to your Google account and are hidden while signed out. Already downloaded offline packs remain ready on this phone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onDismiss()
                        onSignOutConfirmed()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DangerRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showSignOutConfirm = false }) {
                    Text("Stay Signed In")
                }
            }
        )
    }

    pendingDeletePack?.let { target ->
        val installedSize = (visionCatalogState.packs[target] as? VisionPackState.Ready)?.sizeBytes
            ?: target.approxBytes
        val isRemovingActive = visionCatalogState.activeModel.packId == target
        val fallbackNote = if (isRemovingActive) {
            "Offline scans will switch back to Observer (default, built-in), and you can re-download ${target.shortBadgeLabel} anytime."
        } else {
            "${visionCatalogState.activeModel.shortBadgeLabel} will stay equipped for offline scans, and you can re-download ${target.shortBadgeLabel} anytime."
        }
        AlertDialog(
            onDismissRequest = { pendingDeletePack = null },
            title = { Text("Remove ${target.shortBadgeLabel}?") },
            text = {
                Text("This clears ${formatVisionByteSize(installedSize)} from your Bag. $fallbackNote")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeletePack = null
                        onDeleteVisionPack(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DangerRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_remove_vision_pack_button")
                ) {
                    Text("Remove Pack")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingDeletePack = null }) {
                    Text("Keep Pack")
                }
            }
        )
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        CompositionLocalProvider(androidx.compose.ui.platform.LocalUriHandler provides uriHandler) {
        @Suppress("UnusedBoxWithConstraintsScope")
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val sheetMaxHeight = maxHeight * 0.88f

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = sheetMaxHeight)
                    .testTag("settings_bottom_sheet")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Account, shortcuts, offline vision & diagnostics",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_settings_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Settings"
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // 1. Trainer Account
                    TrainerAccountCard(
                        trainerEmail = trainerEmail,
                        isSignedIn = isSignedIn,
                        isSignInInProgress = isSignInInProgress,
                        onSignInRequested = onSignInRequested,
                        onRequestSignOut = { showSignOutConfirm = true }
                    )

                    // 2. Scanner Preferences (Tips & Auto-Save Scans)
                    ScannerPreferencesSection(
                        showTips = showTips,
                        autoSave = autoSave,
                        onToggleTips = { enabled ->
                            showTips = enabled
                            onUpdateShortcutPrefs(selectedKeys, enabled, autoSave)
                        },
                        onToggleAutoSave = { enabled ->
                            autoSave = enabled
                            onUpdateShortcutPrefs(selectedKeys, showTips, enabled)
                        }
                    )

                    // 3. Offline Vision Models (Observer + optional Vision Packs)
                    OfflineVisionPacksSection(
                        visionCatalogState = visionCatalogState,
                        onDownloadVisionPack = onDownloadVisionPack,
                        onCancelDownload = onCancelVisionDownload,
                        onSelectActiveModel = onSelectActiveModel,
                        onRequestDelete = { pendingDeletePack = it },
                        onClearLegacyGemmaStorage = onClearLegacyGemmaStorage,
                        isSignedIn = isSignedIn
                    )

                    // 4. Phone Speed Check
                    OnDeviceBenchmarkPanel(
                        benchmarkState = visionCatalogState.benchmarkState,
                        onRunBenchmark = onRunDeviceBenchmark
                    )

                    // 5. Scan Diagnostics
                    DebugModeCard(
                        debugModeEnabled = debugModeEnabled,
                        scanTraceLogs = scanTraceLogs,
                        onToggleDebugMode = onToggleDebugMode,
                        onClearLogs = onClearScanTraceLogs,
                        onLogsCopied = onScanLogsCopied
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun TrainerAccountCard(
    trainerEmail: String?,
    isSignedIn: Boolean,
    isSignInInProgress: Boolean,
    onSignInRequested: () -> Unit,
    onRequestSignOut: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trainer_account_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.AccountCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(38.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Trainer Account", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (isSignedIn) {
                            trainerEmail ?: "Signed in with Google"
                        } else {
                            "Guest Explorer (On-Device)"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isSignedIn) {
                OutlinedButton(
                    onClick = onRequestSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sign_out_button"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sign Out")
                }
            } else {
                Text(
                    text = "Sightings are saved locally on this device. Sign in with Google to back up your ${AppConfig.APP_NAME} and download Scout or Ranger packs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onSignInRequested,
                    enabled = !isSignInInProgress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_sign_in_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isSignInInProgress) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Signing In...")
                    } else {
                        Icon(
                            imageVector = Icons.Filled.CatchingPokemon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign in with Google")
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerPreferencesSection(
    showTips: Boolean,
    autoSave: Boolean,
    onToggleTips: (Boolean) -> Unit,
    onToggleAutoSave: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scanner_preferences_settings_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Scanner Preferences",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Show helpful Scanner tips", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Expands photo tips by default on the Scanner screen",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = showTips,
                onCheckedChange = onToggleTips,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("show_scanner_tips_switch")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto-Save Scans", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Automatically catch AI photo matches into ${AppConfig.APP_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = autoSave,
                onCheckedChange = onToggleAutoSave,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("auto_save_scans_switch")
            )
        }
    }
}
