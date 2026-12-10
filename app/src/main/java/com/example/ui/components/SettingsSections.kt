package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.OfflineVisionModel
import com.example.data.ai.ScanTraceEntry
import com.example.data.ai.VisionBenchmarkState
import com.example.data.ai.VisionCatalogState
import com.example.data.ai.VisionPackId
import com.example.data.ai.VisionPackState
import com.example.data.ai.VisionTechnicalSpecsCatalog
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CobaltBlueSoft
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedSoft
import com.example.ui.theme.ElectricGoldDark
import com.example.ui.theme.ElectricGoldSoft
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.SuccessEmeraldSoft
import com.example.ui.theme.WildDexCrimson
import com.example.ui.theme.WildDexCrimsonSoft
import java.util.Locale

@Composable
internal fun OfflineVisionPacksSection(
    visionCatalogState: VisionCatalogState,
    onDownloadVisionPack: (VisionPackId) -> Unit,
    onCancelDownload: (VisionPackId) -> Unit,
    onSelectActiveModel: (OfflineVisionModel) -> Unit,
    onRequestDelete: (VisionPackId) -> Unit,
    onClearLegacyGemmaStorage: () -> Unit,
    isSignedIn: Boolean = true
) {
    val activeModel = visionCatalogState.activeModel
    val subtitleText =
        "Equipped: ${activeModel.shortBadgeLabel} • Bag space: ${formatVisionByteSize(visionCatalogState.availableFreeBytes)}"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offline_vision_packs_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CobaltBlueSoft,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Memory,
                        contentDescription = "Offline Vision Models",
                        tint = CobaltBlue
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Offline Vision Models", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(
            text = "Identifies wildlife right on your phone in a snap—works completely offline with gentle battery use. Observer is built in as your default, and you can add optional Vision Packs anytime.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (visionCatalogState.legacyGemmaBytesOnDisk > 0L) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("legacy_gemma_cleanup_banner"),
                shape = RoundedCornerShape(16.dp),
                color = ElectricGoldSoft.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, ElectricGoldDark.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Extra Unused Scanner Files Found (${formatVisionByteSize(visionCatalogState.legacyGemmaBytesOnDisk)})",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricGoldDark
                    )
                    Text(
                        text = "Clear leftover files from an earlier scanner version to free up Bag space.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedButton(
                        onClick = onClearLegacyGemmaStorage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("clear_legacy_gemma_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CleaningServices,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Free Extra Space (${formatVisionByteSize(visionCatalogState.legacyGemmaBytesOnDisk)})")
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ObserverModelRowCard(
                isActive = activeModel == OfflineVisionModel.OBSERVER,
                onSelectActive = { onSelectActiveModel(OfflineVisionModel.OBSERVER) }
            )

            VisionPackId.orderedCatalog.forEach { spec ->
                val packState = visionCatalogState.packs[spec] ?: VisionPackState.NotInstalled
                val model = OfflineVisionModel.fromPackId(spec)
                val isActive = activeModel == model
                VisionPackRowCard(
                    spec = spec,
                    packState = packState,
                    isActive = isActive,
                    isSignedIn = isSignedIn,
                    onDownload = { onDownloadVisionPack(spec) },
                    onCancelDownload = { onCancelDownload(spec) },
                    onSelectActive = { onSelectActiveModel(model) },
                    onRequestDelete = { onRequestDelete(spec) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObserverModelRowCard(
    isActive: Boolean,
    onSelectActive: () -> Unit
) {
    val model = OfflineVisionModel.OBSERVER
    val borderColor = if (isActive) SuccessEmerald else MaterialTheme.colorScheme.outline
    val containerColor = if (isActive) {
        SuccessEmeraldSoft.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vision_pack_card_${model.storageSlug}"),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(if (isActive) 1.75.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CobaltBlueSoft
                    ) {
                        Text(
                            text = model.tierTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = CobaltBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ElectricGoldSoft
                    ) {
                        Text(
                            text = "Always Ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricGoldDark,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (isActive) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = SuccessEmeraldSoft
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Equipped model",
                                    tint = SuccessEmerald,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Equipped",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SuccessEmerald
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = model.capabilitySummary,
                style = MaterialTheme.typography.labelMedium,
                color = CobaltBlue
            )

            Text(
                text = model.trainerDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = SuccessEmeraldSoft.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, SuccessEmerald.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = null,
                            tint = SuccessEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Offline Vision",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SuccessEmerald
                        )
                    }
                    Text(
                        text = "Built-in • No Download",
                        style = MaterialTheme.typography.labelMedium,
                        color = SuccessEmerald
                    )
                }
            }

            if (!isActive) {
                Button(
                    onClick = onSelectActive,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("equip_vision_pack_${model.storageSlug}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WildDexCrimson,
                        contentColor = Color.White
                    )
                ) {
                    Text("Equip Observer")
                }
            } else {
                Surface(
                    modifier = Modifier.testTag("active_vision_pack_badge_${model.storageSlug}"),
                    shape = RoundedCornerShape(999.dp),
                    color = SuccessEmeraldSoft,
                    border = BorderStroke(1.dp, SuccessEmerald.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = SuccessEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Active in Scanner",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = SuccessEmerald
                        )
                    }
                }
            }

            VisionTechnicalSpecsSection(
                specs = VisionTechnicalSpecsCatalog.forModel(model),
                tagKey = model.storageSlug
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisionPackRowCard(
    spec: VisionPackId,
    packState: VisionPackState,
    isActive: Boolean,
    isSignedIn: Boolean,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onSelectActive: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val isRecommendedStarter = spec == VisionPackId.SCOUT_LITE0
    val borderColor = when {
        isActive -> SuccessEmerald
        isRecommendedStarter && packState is VisionPackState.NotInstalled -> WildDexCrimson.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outline
    }
    val containerColor = if (isActive) {
        SuccessEmeraldSoft.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vision_pack_card_${spec.storageSlug}"),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(if (isActive) 1.75.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = spec.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isRecommendedStarter) WildDexCrimsonSoft else ElectricGoldSoft
                    ) {
                        Text(
                            text = spec.tierTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isRecommendedStarter) WildDexCrimson else ElectricGoldDark,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CobaltBlueSoft
                    ) {
                        Text(
                            text = spec.quantizationLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = CobaltBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (isActive) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = SuccessEmeraldSoft
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Equipped pack",
                                    tint = SuccessEmerald,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Equipped",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SuccessEmerald
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = spec.hardwareProfile,
                style = MaterialTheme.typography.labelMedium,
                color = CobaltBlue
            )

            Text(
                text = spec.trainerDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            when (packState) {
                is VisionPackState.NotInstalled -> {
                    if (isActive) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = DangerRedSoft,
                            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "${spec.shortBadgeLabel} is equipped, but its file isn't downloaded yet. Download it below or equip Observer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DangerRed,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    if (!isSignedIn) {
                        Text(
                            text = "Requires Google Sign-In to download • Works offline once saved",
                            style = MaterialTheme.typography.labelSmall,
                            color = CobaltBlue,
                            modifier = Modifier.testTag("vision_pack_auth_note_${spec.storageSlug}")
                        )
                    }
                    Button(
                        onClick = onDownload,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("download_vision_pack_${spec.storageSlug}"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecommendedStarter) WildDexCrimson else CobaltBlue,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        val label = if (isSignedIn) {
                            "Download ${spec.shortBadgeLabel} (${formatVisionByteSize(spec.approxBytes)})"
                        } else {
                            "Sign in to Download ${spec.shortBadgeLabel} (${formatVisionByteSize(spec.approxBytes)})"
                        }
                        Text(label)
                    }
                }

                is VisionPackState.Downloading -> {
                    val total = packState.totalBytes.coerceAtLeast(1L)
                    val progress = (packState.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    val percent = (progress * 100f).toInt().coerceIn(0, 100)

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Downloading ${spec.shortBadgeLabel}... $percent%",
                                style = MaterialTheme.typography.labelLarge,
                                color = CobaltBlue
                            )
                            Text(
                                text = "${formatVisionByteSize(packState.downloadedBytes)} / ${formatVisionByteSize(total)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = CobaltBlue,
                            trackColor = CobaltBlueSoft
                        )
                        OutlinedButton(
                            onClick = onCancelDownload,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("cancel_vision_pack_${spec.storageSlug}"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cancel Download")
                        }
                    }
                }

                is VisionPackState.Ready -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = SuccessEmeraldSoft.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, SuccessEmerald.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Memory,
                                    contentDescription = null,
                                    tint = SuccessEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Offline Vision",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = SuccessEmerald
                                )
                            }
                            Text(
                                text = "In Bag (${formatVisionByteSize(packState.sizeBytes)})",
                                style = MaterialTheme.typography.labelMedium,
                                color = SuccessEmerald
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isActive) {
                            Button(
                                onClick = onSelectActive,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("equip_vision_pack_${spec.storageSlug}"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = WildDexCrimson,
                                    contentColor = Color.White
                                )
                            ) {
                                Text("Equip Pack")
                            }
                        } else {
                            // Non-interactive status badge rather than a button
                            Surface(
                                modifier = Modifier.testTag("active_vision_pack_badge_${spec.storageSlug}"),
                                shape = RoundedCornerShape(999.dp),
                                color = SuccessEmeraldSoft,
                                border = BorderStroke(1.dp, SuccessEmerald.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = SuccessEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Active in Scanner",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SuccessEmerald
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        OutlinedButton(
                            onClick = onRequestDelete,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("remove_vision_pack_${spec.storageSlug}"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                            border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Remove")
                        }
                    }
                }

                is VisionPackState.Error -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = DangerRedSoft,
                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = DangerRed,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = packState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = DangerRed
                            )
                        }
                    }
                    Button(
                        onClick = onDownload,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("retry_vision_pack_${spec.storageSlug}"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        val retryLabel = if (isSignedIn) {
                            "Retry ${spec.shortBadgeLabel}"
                        } else {
                            "Sign in to Retry ${spec.shortBadgeLabel}"
                        }
                        Text(retryLabel)
                    }
                }
            }

            VisionTechnicalSpecsSection(
                specs = VisionTechnicalSpecsCatalog.forPack(spec),
                tagKey = spec.storageSlug
            )
        }
    }
}

@Composable
internal fun OnDeviceBenchmarkPanel(
    benchmarkState: VisionBenchmarkState,
    onRunBenchmark: () -> Unit
) {
    val isRunning = benchmarkState is VisionBenchmarkState.Running
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_benchmark_panel"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CobaltBlueSoft,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = "Phone speed check",
                            tint = CobaltBlue
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Phone Speed Check",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Runs 5 quick practice scans on the Red Fox sample to check your phone's scan speed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            when (benchmarkState) {
                is VisionBenchmarkState.Idle -> Unit
                is VisionBenchmarkState.Running -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = CobaltBlue
                        )
                        Text(
                            text = "Checking speed with ${benchmarkState.engineLabel}...",
                            style = MaterialTheme.typography.bodySmall,
                            color = CobaltBlue
                        )
                    }
                }
                is VisionBenchmarkState.Completed -> {
                    val accent = if (benchmarkState.passedTarget) SuccessEmerald else ElectricGoldDark
                    val bg = if (benchmarkState.passedTarget) SuccessEmeraldSoft.copy(alpha = 0.65f) else ElectricGoldSoft.copy(alpha = 0.75f)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("benchmark_result_card"),
                        shape = RoundedCornerShape(12.dp),
                        color = bg,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = benchmarkState.engineLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = accent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = if (benchmarkState.passedTarget) "Super Fast" else "Steady",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Average: ${benchmarkState.avgMs} ms per scan (fastest ${benchmarkState.minMs} ms)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Memory used: ${String.format(Locale.US, "%.1f MB", benchmarkState.ramDeltaMb)} • Match: ${benchmarkState.topPrediction}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (benchmarkState.threadSweepResults.isNotEmpty()) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    color = accent.copy(alpha = 0.25f)
                                )
                                Text(
                                    text = "Thread Sweep (Scout & Ranger)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accent
                                )
                                benchmarkState.threadSweepResults.forEach { row ->
                                    Text(
                                        text = "${row.engineLabel} (${row.numThreads}T): avg ${row.avgMs} ms (min ${row.minMs} ms, load ${row.modelLoadMs} ms) • ${row.topPrediction}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            benchmarkState.skippedPacksNote?.let { note ->
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                is VisionBenchmarkState.Failed -> {
                    Text(
                        text = benchmarkState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerRed
                    )
                }
            }

            OutlinedButton(
                onClick = onRunBenchmark,
                enabled = !isRunning,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("run_benchmark_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isRunning) "Checking Speed..." else "Check Speed on This Phone")
            }
        }
    }
}

@Composable
internal fun DebugModeCard(
    debugModeEnabled: Boolean,
    scanTraceLogs: List<ScanTraceEntry>,
    onToggleDebugMode: (Boolean) -> Unit,
    onClearLogs: () -> Unit,
    onLogsCopied: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("debug_mode_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CobaltBlueSoft,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.BugReport,
                            contentDescription = "Debug Mode",
                            tint = CobaltBlue
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Scan Diagnostics", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Show step-by-step scan timing and trace logs for troubleshooting.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = debugModeEnabled,
                    onCheckedChange = onToggleDebugMode,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("debug_mode_switch")
                )
            }

            AnimatedVisibility(visible = debugModeEnabled) {
                ScanTraceViewerPanel(
                    entries = scanTraceLogs,
                    onClearLogs = onClearLogs,
                    onLogsCopied = onLogsCopied,
                    maxListHeightDp = 280
                )
            }
        }
    }
}

internal fun formatVisionByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val gb = bytes / 1_000_000_000.0
    return if (gb >= 1.0) {
        String.format(Locale.US, "%.2f GB", gb)
    } else {
        val mb = bytes / 1_000_000.0
        String.format(Locale.US, "%.1f MB", mb)
    }
}
