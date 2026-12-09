package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.AppConfig
import com.example.R
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.ScanTraceStore
import com.example.data.ai.VisionCatalogState
import com.example.data.models.OfflineConfidencePolicy
import com.example.data.models.ShortcutPreferences
import com.example.data.models.SpeciesEntry
import com.example.ui.components.AiEngineBadge
import com.example.ui.components.CreatureThumbnail
import com.example.ui.components.ElasticBottomOverscrollContainer
import com.example.ui.components.RarityBadge
import com.example.ui.components.VisionPreprocessingVisualizer
import com.example.ui.components.WildDexTopBar
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CobaltBlueSoft
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedSoft
import com.example.ui.theme.ElectricGold
import com.example.ui.theme.ElectricGoldDark
import com.example.ui.theme.ElectricGoldSoft
import com.example.ui.theme.InkCharcoal
import com.example.ui.theme.InkMuted
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.SuccessEmeraldSoft
import com.example.ui.theme.WarmSurfaceVariant
import com.example.ui.theme.WildDexCrimson
import com.example.ui.theme.WildDexCrimsonSoft
import com.example.ui.viewmodel.ScannerUiState
import com.example.ui.viewmodel.UiState

@Composable
fun ScannerScreen(
    scannerState: ScannerUiState,
    visionCatalogState: VisionCatalogState,
    creaturesState: UiState<List<SpeciesEntry>>,
    shortcutPrefs: ShortcutPreferences,
    caughtCount: Int,
    onPickPhotoResult: (Uri) -> Unit,
    onRetryLastPhoto: (Uri) -> Unit,
    onConsentOnlineScan: (Uri) -> Unit,
    onCancelScan: () -> Unit,
    onDismissError: () -> Unit,
    onTrySample: (SpeciesEntry?) -> Unit,
    onCreatureClick: (String) -> Unit,
    onToggleScannerTips: (Boolean) -> Unit,
    onOpenOfflineEngineSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            ScanTraceStore.d(SCANNER_LOG_TAG, "Photo picker returned uri=$uri")
            onPickPhotoResult(uri)
        } else {
            ScanTraceStore.d(SCANNER_LOG_TAG, "Photo picker dismissed without selection")
        }
    }

    fun launchPhotoPicker() {
        ScanTraceStore.d(SCANNER_LOG_TAG, "Launching Android Photo Picker (ImageOnly)")
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val isBusy = scannerState is ScannerUiState.ReadingPhoto || scannerState is ScannerUiState.Identifying
    val recentCreatures = remember(creaturesState) {
        (creaturesState as? UiState.Success)?.data?.take(MAX_RECENT_CREATURES).orEmpty()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        WildDexTopBar(
            title = "Field Scanner",
            subtitle = "$caughtCount creatures in your ${AppConfig.APP_NAME}",
            onSettingsClick = onOpenSettings
        )

        val scrollState = rememberScrollState()
        ElasticBottomOverscrollContainer(
            canOverscrollBottom = { !scrollState.canScrollForward },
            testTag = "scanner_bottom_overscroll_container",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Primary Scanning Card (lens + copy + primary CTA unified)
                    PrimaryScanningCard(
                        scannerState = scannerState,
                        visionCatalogState = visionCatalogState,
                        isBusy = isBusy,
                        onLaunchPhotoPicker = ::launchPhotoPicker,
                        onRetryLastPhoto = onRetryLastPhoto,
                        onConsentOnlineScan = onConsentOnlineScan,
                        onCancelScan = onCancelScan,
                        onDismissError = onDismissError
                    )

                    // 2. Single Secondary Sample Action
                    OutlinedButton(
                        onClick = { onTrySample(null) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("try_sample_button"),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, ElectricGoldDark.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ElectricGoldSoft.copy(alpha = 0.55f),
                            contentColor = InkCharcoal
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Pets,
                            contentDescription = null,
                            tint = ElectricGoldDark
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_try_sample),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    // 3. Recently Spotted Secondary Strip
                    RecentlySpottedSection(
                        creaturesState = creaturesState,
                        recentCreatures = recentCreatures,
                        onCreatureClick = onCreatureClick
                    )

                    // 4. Secondary Status & Collapsible Onboarding Tips
                    ConsolidatedScannerStatusCard(
                        scannerState = scannerState,
                        visionCatalogState = visionCatalogState,
                        onClick = onOpenOfflineEngineSettings
                    )

                    CollapsibleQuickTipsCard(
                        showTipsByDefault = shortcutPrefs.showScannerTips,
                        onDismissTipsPreference = { onToggleScannerTips(false) }
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun PrimaryScanningCard(
    scannerState: ScannerUiState,
    visionCatalogState: VisionCatalogState,
    isBusy: Boolean,
    onLaunchPhotoPicker: () -> Unit,
    onRetryLastPhoto: (Uri) -> Unit,
    onConsentOnlineScan: (Uri) -> Unit,
    onCancelScan: () -> Unit,
    onDismissError: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("primary_scan_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, WildDexCrimson.copy(alpha = 0.25f)),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (scannerState) {
                is ScannerUiState.Identifying -> {
                    VisionPreprocessingVisualizer(
                        photoUri = scannerState.photoUri,
                        previewBitmap = scannerState.previewBitmap,
                        preprocessingPreview = scannerState.preprocessingPreview
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                        color = WildDexCrimson,
                        trackColor = WildDexCrimsonSoft
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onCancelScan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("cancel_scan_button"),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = WildDexCrimson
                        ),
                        border = BorderStroke(1.5.dp, WildDexCrimson)
                    ) {
                        Icon(Icons.Filled.Cancel, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_cancel_scan),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                is ScannerUiState.ReadingPhoto -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(WarmSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = WildDexCrimson)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Preparing your photo...",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onCancelScan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("cancel_scan_button"),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = WildDexCrimson
                        ),
                        border = BorderStroke(1.5.dp, WildDexCrimson)
                    ) {
                        Icon(Icons.Filled.Cancel, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_cancel_scan),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                is ScannerUiState.Error -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (!scannerState.lastPhotoUri.isNullOrBlank()) {
                            AsyncImage(
                                model = scannerState.lastPhotoUri,
                                contentDescription = "Selected photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(132.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = DangerRedSoft,
                            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scan_error_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = DangerRed
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = scannerState.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = DangerRed
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = scannerState.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                        if (scannerState.lowConfidenceScore != null || scannerState.canRequestOnlineFallback) {
                            val sourceModel = scannerState.lowConfidenceModel ?: visionCatalogState.activeModel
                            val confidenceEval = scannerState.lowConfidenceScore?.let {
                                OfflineConfidencePolicy.evaluate(it)
                            }
                            val noticeTitle = if (confidenceEval != null) {
                                "Low ${sourceModel.displayName} Confidence (${confidenceEval.formattedPercent})"
                            } else {
                                "Low ${sourceModel.displayName} Confidence"
                            }
                            val noticeBody = if (scannerState.canRequestOnlineFallback) {
                                "${sourceModel.displayName} couldn't confirm this sighting confidently offline. You can ask the Online Expert to inspect this photo."
                            } else {
                                "${sourceModel.displayName} couldn't confirm this sighting confidently offline. Try a closer, well-lit photo."
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = ElectricGoldSoft,
                                border = BorderStroke(1.dp, ElectricGoldDark.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("low_confidence_notice")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = ElectricGoldDark
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = noticeTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ElectricGoldDark
                                        )
                                        Text(
                                            text = noticeBody,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = InkCharcoal
                                        )
                                    }
                                }
                            }
                        }
                        if (scannerState.canRequestOnlineFallback && !scannerState.lastPhotoUri.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    ScanTraceStore.d(
                                        SCANNER_LOG_TAG,
                                        "User consented to Online Expert for uri=${scannerState.lastPhotoUri}"
                                    )
                                    onConsentOnlineScan(Uri.parse(scannerState.lastPhotoUri))
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CobaltBlue,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("consent_online_scan_button")
                            ) {
                                Icon(Icons.Filled.CloudDone, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Ask Online Expert")
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Online matching only runs with your permission.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!scannerState.lastPhotoUri.isNullOrBlank()) {
                                Button(
                                    onClick = {
                                        ScanTraceStore.d(
                                            SCANNER_LOG_TAG,
                                            "Retrying scan for uri=${scannerState.lastPhotoUri}"
                                        )
                                        onRetryLastPhoto(Uri.parse(scannerState.lastPhotoUri))
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("retry_scan_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                            OutlinedButton(
                                onClick = onDismissError,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dismiss_scan_error_button")
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }

                else -> {
                    WildDexLensHero()
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Point ${AppConfig.APP_NAME} at any animal photo",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Select a photo from your library to identify its species, rarity, and traits.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = onLaunchPhotoPicker,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("choose_photo_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WildDexCrimson,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_choose_photo),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentlySpottedSection(
    creaturesState: UiState<List<SpeciesEntry>>,
    recentCreatures: List<SpeciesEntry>,
    onCreatureClick: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recently_spotted_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Recently Spotted",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (recentCreatures.isNotEmpty()) {
                Text(
                    text = "Latest ${recentCreatures.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when {
            creaturesState is UiState.Loading -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = WarmSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = WildDexCrimson
                        )
                        Text(
                            text = "Loading recent sightings...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            recentCreatures.isEmpty() -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = WarmSurfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recently_spotted_empty")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Pets,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "No creatures spotted yet. Choose a photo or try a sample creature to start your ${AppConfig.APP_NAME}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            else -> {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recently_spotted_list"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    items(
                        items = recentCreatures,
                        key = { it.id.ifBlank { "${it.speciesKey}_${it.commonName}" } }
                    ) { species ->
                        Surface(
                            onClick = { onCreatureClick(species.id) },
                            modifier = Modifier
                                .width(138.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("recent_creature_card_${species.speciesKey}"),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CreatureThumbnail(
                                    species = species,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(78.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    showBorder = false,
                                    fallbackIconSize = 24.dp
                                )
                                Text(
                                    text = species.commonName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                RarityBadge(rarity = species.rarityTier)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsolidatedScannerStatusCard(
    scannerState: ScannerUiState,
    visionCatalogState: VisionCatalogState,
    onClick: () -> Unit
) {
    val activeModel = visionCatalogState.activeModel
    val activeModelReady = visionCatalogState.isActiveModelReady
    val downloadingPair = visionCatalogState.primaryDownloading
    val errorPair = visionCatalogState.primaryError

    val scanTitle = when (scannerState) {
        is ScannerUiState.Idle -> "Ready to scan"
        is ScannerUiState.ReadingPhoto -> "Reading selected photo..."
        is ScannerUiState.Identifying -> scannerState.stageLabel
        is ScannerUiState.MatchFound -> "Last match: ${scannerState.creatureName}"
        is ScannerUiState.Cancelled -> "Scan cancelled — ready to scan"
        is ScannerUiState.Error -> scannerState.title
    }

    val modelStatusLine = when {
        downloadingPair != null -> {
            val (spec, dlState) = downloadingPair
            val pct = if (dlState.totalBytes > 0L) {
                ((dlState.downloadedBytes * 100L) / dlState.totalBytes)
                    .toInt()
                    .coerceIn(0, 100)
            } else {
                0
            }
            "Downloading ${spec.shortBadgeLabel} ($pct%) • ${activeModel.shortBadgeLabel} active"
        }
        !activeModelReady ->
            "${activeModel.shortBadgeLabel} unavailable • Tap to manage"
        activeModel == OfflineVisionModel.OBSERVER && errorPair != null ->
            "${errorPair.first.shortBadgeLabel} needs attention • Offline ready: Observer"
        else ->
            "Offline ready • ${activeModel.shortBadgeLabel}"
    }

    val isScanError = scannerState is ScannerUiState.Error
    val isScanBusy = scannerState is ScannerUiState.ReadingPhoto || scannerState is ScannerUiState.Identifying
    val isModelUnavailable = !activeModelReady
    val isPackErrorWarning = activeModel == OfflineVisionModel.OBSERVER && errorPair != null
    val isDownloading = downloadingPair != null

    val statusStyle: StatusVisualStyle = when {
        isScanError || isModelUnavailable -> StatusVisualStyle(
            background = DangerRedSoft,
            foreground = DangerRed,
            icon = Icons.Filled.ErrorOutline
        )
        isScanBusy -> StatusVisualStyle(
            background = ElectricGoldSoft,
            foreground = ElectricGoldDark,
            icon = Icons.Filled.Pets
        )
        isDownloading -> StatusVisualStyle(
            background = CobaltBlueSoft,
            foreground = CobaltBlue,
            icon = Icons.Filled.Memory
        )
        isPackErrorWarning -> StatusVisualStyle(
            background = ElectricGoldSoft,
            foreground = ElectricGoldDark,
            icon = Icons.Filled.Info
        )
        scannerState is ScannerUiState.Cancelled -> StatusVisualStyle(
            background = WarmSurfaceVariant,
            foreground = InkMuted,
            icon = Icons.Filled.CheckCircle
        )
        else -> StatusVisualStyle(
            background = SuccessEmeraldSoft.copy(alpha = 0.78f),
            foreground = SuccessEmerald,
            icon = Icons.Filled.CheckCircle
        )
    }

    val matchSource = (scannerState as? ScannerUiState.MatchFound)?.aiSource

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("consolidated_scanner_status_card"),
        shape = RoundedCornerShape(14.dp),
        color = statusStyle.background,
        border = BorderStroke(1.dp, statusStyle.foreground.copy(alpha = 0.32f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = statusStyle.icon,
                contentDescription = scanTitle,
                tint = statusStyle.foreground,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = scanTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = statusStyle.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = modelStatusLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusStyle.foreground.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            when {
                matchSource != null -> AiEngineBadge(source = matchSource)
                isDownloading -> CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = statusStyle.foreground
                )
                else -> Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Manage offline vision models",
                    tint = statusStyle.foreground.copy(alpha = 0.75f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CollapsibleQuickTipsCard(
    showTipsByDefault: Boolean,
    onDismissTipsPreference: () -> Unit
) {
    var expanded by remember(showTipsByDefault) { mutableStateOf(showTipsByDefault) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "quickTipsChevron"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_tips_card"),
        shape = RoundedCornerShape(16.dp),
        color = CobaltBlueSoft.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, CobaltBlue.copy(alpha = 0.22f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = {
                    val nextExpanded = !expanded
                    expanded = nextExpanded
                    if (!nextExpanded && showTipsByDefault) {
                        onDismissTipsPreference()
                    }
                },
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("quick_tips_toggle")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lightbulb,
                        contentDescription = null,
                        tint = CobaltBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Quick tips for best pictures",
                        style = MaterialTheme.typography.labelLarge,
                        color = CobaltBlue,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse photo tips" else "Expand photo tips",
                        tint = CobaltBlue,
                        modifier = Modifier.rotate(chevronRotation)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(200)) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                        .testTag("quick_tips_body"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = CobaltBlue.copy(alpha = 0.16f))
                    SCANNER_PHOTO_TIPS.forEach { tip ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodySmall,
                                color = CobaltBlue,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tip,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkCharcoal
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class StatusVisualStyle(
    val background: Color,
    val foreground: Color,
    val icon: ImageVector
)

@Composable
private fun WildDexLensHero() {
    val infiniteTransition = rememberInfiniteTransition(label = "lensPulse")
    val ringScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ringScale"
    )

    Box(
        modifier = Modifier.size(80.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = WildDexCrimsonSoft,
                radius = (size.minDimension / 2f) * ringScale
            )
            drawCircle(
                color = WildDexCrimson,
                radius = size.minDimension / 2.6f,
                style = Stroke(width = 4.dp.toPx())
            )
            drawCircle(
                color = CobaltBlue,
                radius = size.minDimension / 3.4f
            )
            drawCircle(
                color = ElectricGold,
                radius = size.minDimension / 3.4f,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.65f),
                radius = size.minDimension / 11f,
                center = Offset(size.width * 0.41f, size.height * 0.40f)
            )
        }
    }
}

private val SCANNER_PHOTO_TIPS = listOf(
    "Use bright, natural light so markings and colors stay sharp.",
    "Pick close-ups where the animal fills most of the frame.",
    "Avoid heavy motion blur or harsh shadows when choosing a photo."
)

private const val MAX_RECENT_CREATURES = 6
private const val SCANNER_LOG_TAG = "ScannerScreen"
