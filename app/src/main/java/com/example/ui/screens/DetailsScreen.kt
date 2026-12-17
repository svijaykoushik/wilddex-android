package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CatchingPokemon
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.dex.DexProfiles
import com.example.AppConfig
import com.example.R
import com.example.data.models.AiEngineSource
import com.example.data.models.OfflineConfidenceEvaluation
import com.example.data.models.OfflineConfidenceTier
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import com.example.data.models.resolveOfflineConfidence
import com.example.ui.components.AiEngineBadge
import com.example.ui.components.CreatureDetailsTabBar
import com.example.ui.components.CreatureThumbnail
import com.example.ui.components.ElasticBottomOverscrollContainer
import com.example.ui.components.IdentificationDetailsSection
import com.example.ui.components.RarityBadge
import com.example.ui.components.WildDexTopBar
import com.example.ui.components.rarityColors
import com.example.ui.components.tabSwipeGestureGuard
import com.example.ui.theme.*
import com.example.util.VoiceNarrator
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailsScreen(
    species: SpeciesEntry?,
    onBack: () -> Unit,
    onGoToScanner: () -> Unit,
    onCatchCreature: (SpeciesEntry) -> Unit,
    onToggleFavorite: (SpeciesEntry) -> Unit,
    onRenameCreature: (SpeciesEntry, String) -> Unit,
    onReleaseCreature: (SpeciesEntry) -> Unit,
    onOpenSettings: () -> Unit,
    isActionInProgress: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val voiceNarrator = remember { VoiceNarrator(context) }
    val isSpeaking by voiceNarrator.isSpeaking.collectAsStateWithLifecycle()

    BackHandler {
        voiceNarrator.stop()
        onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceNarrator.shutdown()
        }
    }

    var targetReleaseSpecies by remember { mutableStateOf<SpeciesEntry?>(null) }
    var targetRenameSpecies by remember { mutableStateOf<SpeciesEntry?>(null) }

    if (species == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            WildDexTopBar(
                title = "Creature Card",
                subtitle = "Entry not found",
                onSettingsClick = onOpenSettings,
                onBackClick = onBack,
                backLabel = "Back"
            )
            MissingCreatureCard(
                onBack = onBack,
                onGoToScanner = onGoToScanner
            )
        }
        return
    }

    val isCaught = species.id.isNotBlank()

    targetReleaseSpecies?.let { releaseTarget ->
        ReleaseCreatureDialog(
            species = releaseTarget,
            onConfirm = {
                targetReleaseSpecies = null
                voiceNarrator.stop()
                onReleaseCreature(releaseTarget)
            },
            onDismiss = { targetReleaseSpecies = null }
        )
    }

    targetRenameSpecies?.let { renameTarget ->
        RenameCreatureDialog(
            species = renameTarget,
            onConfirm = { newName ->
                onRenameCreature(renameTarget, newName)
                targetRenameSpecies = null
            },
            onDismiss = { targetRenameSpecies = null }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        WildDexTopBar(
            title = species.commonName,
            subtitle = if (isCaught) "Caught in ${AppConfig.MY_COLLECTION_NAME}" else "New Discovery • Not Yet Caught",
            onSettingsClick = onOpenSettings,
            onBackClick = {
                voiceNarrator.stop()
                onBack()
            },
            backLabel = "Back"
        )

        CreatureDetailsBody(
            species = species,
            isSpeaking = isSpeaking,
            isActionInProgress = isActionInProgress,
            onSpeak = { text -> voiceNarrator.speak(text) },
            onStopSpeaking = { voiceNarrator.stop() },
            onCatchCreature = onCatchCreature,
            onToggleFavorite = onToggleFavorite,
            onRequestRename = { targetRenameSpecies = species },
            onRequestRelease = { targetReleaseSpecies = species },
            onDiscardDiscovery = {
                voiceNarrator.stop()
                onReleaseCreature(species)
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun MissingCreatureCard(
    onBack: () -> Unit,
    onGoToScanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.widthIn(max = 480.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "This Creature Was Released or Moved",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "It is no longer in your ${AppConfig.APP_NAME}. You can head back or scan a new animal.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("missing_back_button")
                ) {
                    Text("Go Back")
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onGoToScanner,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("missing_scanner_button")
                ) {
                    Text("Return to Scanner")
                }
            }
        }
    }
}

@Composable
internal fun ReleaseCreatureDialog(
    species: SpeciesEntry,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Release ${species.commonName}?") },
        text = {
            Text(
                "This removes ${species.commonName} from your ${AppConfig.APP_NAME} collection. You can tap Undo right afterward if you change your mind."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = DangerRed,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("confirm_release_button")
            ) {
                Text("Release")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_release_button")
            ) {
                Text("Keep")
            }
        }
    )
}

@Composable
internal fun RenameCreatureDialog(
    species: SpeciesEntry,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draftName by remember(species.commonName) { mutableStateOf(species.commonName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nickname Creature") },
        text = {
            OutlinedTextField(
                value = draftName,
                onValueChange = { if (it.length <= 80) draftName = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_creature_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (draftName.isNotBlank()) {
                        onConfirm(draftName)
                    }
                },
                enabled = draftName.isNotBlank(),
                modifier = Modifier.testTag("save_rename_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun CreatureDetailsBody(
    species: SpeciesEntry,
    isSpeaking: Boolean,
    isActionInProgress: Boolean,
    onSpeak: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onCatchCreature: (SpeciesEntry) -> Unit,
    onToggleFavorite: (SpeciesEntry) -> Unit,
    onRequestRename: () -> Unit,
    onRequestRelease: () -> Unit,
    onDiscardDiscovery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCaught = species.id.isNotBlank()
    val (rarityFg, _) = rarityColors(species.rarityTier)
    val profile = DexProfiles.forEntry(species)
    // A profiled creature with no recorded lore has nothing to put under Field Notes.
    val tabs = remember(species.id, species.speciesKey) {
        listOfNotNull("Overview", "Strengths", "Moves", "Field Notes".takeIf { profile?.lore?.isEmpty() != true })
    }
    val tabPagerState = key(species.id) {
        rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    }
    val coroutineScope = rememberCoroutineScope()
    val currentIsSpeaking by rememberUpdatedState(isSpeaking)
    val currentOnStopSpeaking by rememberUpdatedState(onStopSpeaking)

    LaunchedEffect(tabPagerState.currentPage) {
        if (tabPagerState.currentPage != 3 && currentIsSpeaking) {
            currentOnStopSpeaking()
        }
    }

    val scrollState = rememberScrollState()
    ElasticBottomOverscrollContainer(
        canOverscrollBottom = { !scrollState.canScrollForward },
        testTag = "details_bottom_overscroll_container",
        modifier = modifier.fillMaxSize()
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
                    .navigationBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            // Hero Profile Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, rarityFg.copy(alpha = 0.45f)),
                shadowElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Full-bleed hero image clipped to top card radius with flat bottom edge
                    CreatureThumbnail(
                        species = species,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        showBorder = false,
                        fallbackIconSize = 56.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .testTag("details_hero_image")
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Centered title + inline edit icon row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = species.commonName,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = onRequestRename,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("rename_creature_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit nickname",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Centered italic scientific name
                        Text(
                            text = species.scientificName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Centered status badges
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                        ) {
                            RarityBadge(rarity = species.rarityTier)
                            species.engineSource?.let { source ->
                                AiEngineBadge(source = source)
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        if (isCaught) {
                            // Centered circular icon-only action buttons (Favorite & Release)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedIconButton(
                                    onClick = { onToggleFavorite(species) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("details_favorite_button"),
                                    shape = CircleShape,
                                    border = BorderStroke(
                                        1.dp,
                                        if (species.favorite) ElectricGoldDark else NeutralActionBorder
                                    ),
                                    colors = IconButtonDefaults.outlinedIconButtonColors(
                                        containerColor = if (species.favorite) ElectricGoldSoft else MaterialTheme.colorScheme.surface,
                                        contentColor = if (species.favorite) ElectricGoldDark else MaterialTheme.colorScheme.onSurface
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (species.favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                        contentDescription = if (species.favorite) "Favorited" else "Favorite",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                OutlinedIconButton(
                                    onClick = onRequestRelease,
                                    enabled = !isActionInProgress,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("release_creature_button"),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, ReleaseCoralBorder),
                                    colors = IconButtonDefaults.outlinedIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        contentColor = ReleaseCoral
                                    )
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_release_bird),
                                        contentDescription = "Release creature",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        } else {
                            // Uncaught discovery action row: Favorite icon + Catch CTA
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedIconButton(
                                    onClick = { onToggleFavorite(species) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("details_favorite_button"),
                                    shape = CircleShape,
                                    border = BorderStroke(
                                        1.dp,
                                        if (species.favorite) ElectricGoldDark else NeutralActionBorder
                                    ),
                                    colors = IconButtonDefaults.outlinedIconButtonColors(
                                        containerColor = if (species.favorite) ElectricGoldSoft else MaterialTheme.colorScheme.surface,
                                        contentColor = if (species.favorite) ElectricGoldDark else MaterialTheme.colorScheme.onSurface
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (species.favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                        contentDescription = if (species.favorite) "Favorited" else "Favorite",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                Button(
                                    onClick = { onCatchCreature(species) },
                                    enabled = !isActionInProgress,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("catch_creature_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = WildDexCrimson,
                                        contentColor = Color.White
                                    )
                                ) {
                                    if (isActionInProgress) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Catching...")
                                    } else {
                                        Icon(Icons.Filled.CatchingPokemon, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Catch to ${AppConfig.APP_NAME}")
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                onClick = onDiscardDiscovery,
                                enabled = !isActionInProgress,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("discard_discovery_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Discard & Return")
                            }
                        }
                    }
                }
            }

            // Tab Row
            CreatureDetailsTabBar(
                tabs = tabs,
                pagerState = tabPagerState,
                onTabSelected = { index ->
                    if (index != 3 && isSpeaking) onStopSpeaking()
                    coroutineScope.launch {
                        tabPagerState.animateScrollToPage(index)
                    }
                }
            )

            // Tab Content Card (swipeable between tabs with boundary handoff to creature pager)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .tabSwipeGestureGuard(tabPagerState),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                CompositionLocalProvider(LocalOverscrollFactory provides null) {
                    HorizontalPager(
                        state = tabPagerState,
                        verticalAlignment = Alignment.Top,
                        key = { it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                            .testTag("creature_tab_pager")
                    ) { tabIndex ->
                        when (tabIndex) {
                            0 -> OverviewTab(species = species)
                            1 -> StrengthsTab(species = species, accentColor = rarityFg)
                            2 -> MovesTab(species = species)
                            else -> FieldNotesTab(
                                species = species,
                                isSpeaking = isSpeaking,
                                onSpeak = onSpeak,
                                onStopSpeaking = onStopSpeaking
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
internal fun OverviewTab(species: SpeciesEntry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val profile = DexProfiles.forEntry(species)
        if (profile != null) {
            Text(
                text = profile.epithet,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("overview_epithet")
            )
        }
        OverviewRow("Habitat", species.displayHabitat)
        OverviewRow("Diet", species.displayDiet)
        profile?.size?.takeIf { it.isNotEmpty() }?.let { OverviewRow("Size", it) }
        profile?.weight?.takeIf { it.isNotEmpty() }?.let { OverviewRow("Weight", it) }
        OverviewRow("Rarity", species.rarityTier.displayLabel)
        profile?.conservation?.takeIf { it.isNotEmpty() }?.let { OverviewRow("Conservation", it) }
        val sourceLabel = species.engineSource?.detailLabel
            ?: if (species.sourceType == "scanned") "AI Photo Scan" else "Starter Discovery"
        OverviewRow(
            label = "Source",
            value = sourceLabel,
            valueModifier = Modifier.testTag("overview_source_value")
        )
        if (species.engineSource?.isOfflineClassifier == true) {
            val confidence = species.resolveOfflineConfidence()
            OverviewConfidenceRow(confidence = confidence)
            if (confidence?.tier == OfflineConfidenceTier.LOW) {
                val lowConfidenceSourceName = when (species.engineSource) {
                    AiEngineSource.OBSERVER -> "Observer"
                    AiEngineSource.SCOUT -> "Scout"
                    AiEngineSource.RANGER -> "Ranger"
                    else -> "Offline Dex"
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("overview_low_confidence_notice"),
                    shape = RoundedCornerShape(14.dp),
                    color = ElectricGoldSoft,
                    border = BorderStroke(1.dp, ElectricGoldDark.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = ElectricGoldDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Low offline confidence — this earlier $lowConfidenceSourceName sighting wasn't confirmed confidently. Try re-scanning a clearer photo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkCharcoal
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Text(
            text = "About This Creature",
            style = MaterialTheme.typography.titleMedium,
            color = WildDexCrimson
        )
        Text(
            text = profile?.entry ?: species.shortDescription,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (profile != null) {
            if (profile.didYouKnow.isNotEmpty()) {
                Text(
                    text = "Did you know? ${profile.didYouKnow}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "Profile adapted from Wikipedia (CC BY-SA 4.0).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        species.identificationDetails?.let { details ->
            IdentificationDetailsSection(
                details = details,
                recordKey = species.id.ifBlank { "${species.speciesKey}_${species.commonName}" }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewConfidenceRow(confidence: OfflineConfidenceEvaluation?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overview_confidence_row"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Match Confidence",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.35f)
        )
        if (confidence == null) {
            Text(
                text = "Not recorded (earlier scan)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(0.65f)
                    .testTag("overview_confidence_unrecorded")
            )
        } else {
            val (fg, bg) = when (confidence.tier) {
                OfflineConfidenceTier.HIGH -> SuccessEmerald to SuccessEmeraldSoft
                OfflineConfidenceTier.ACCEPTED -> ElectricGoldDark to ElectricGoldSoft
                OfflineConfidenceTier.LOW -> DangerRed to DangerRedSoft
            }
            FlowRow(
                modifier = Modifier.weight(0.65f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = confidence.formattedPercent,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .testTag("overview_confidence_percent")
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = bg,
                    border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .testTag("confidence_tier_badge_${confidence.tier.name.lowercase()}")
                ) {
                    Text(
                        text = confidence.tier.badgeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = fg,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewRow(
    label: String,
    value: String,
    valueModifier: Modifier = Modifier
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.35f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = valueModifier.weight(0.65f)
        )
    }
}

@Composable
private fun StrengthsTab(species: SpeciesEntry, accentColor: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Natural Strengths",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        val profile = DexProfiles.forEntry(species)
        profile?.abilities?.forEach { ability ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(ability.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = ability.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (profile == null) species.abilities.forEach { ability ->
            val animatedProgress by animateFloatAsState(
                targetValue = ability.level.coerceIn(0f, 1f),
                animationSpec = tween(550),
                label = "strength_${ability.name}"
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(ability.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${(ability.level * 100).toInt()} / 100",
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor
                    )
                }
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(50)),
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MovesTab(species: SpeciesEntry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Signature Moves",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        val profile = DexProfiles.forEntry(species)
        val moves = profile?.moves?.map { Triple(it.name, it.type, it.description) }
            ?: species.moves.map { Triple(it.name, it.type, "") }
        moves.forEach { (name, type, description) ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = CobaltBlueSoft
                    ) {
                        Text(
                            text = type,
                            style = MaterialTheme.typography.labelMedium,
                            color = CobaltBlue,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (description.isNotEmpty()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                }
            }
        }
    }
}

@Composable
private fun FieldNotesTab(
    species: SpeciesEntry,
    isSpeaking: Boolean,
    onSpeak: (String) -> Unit,
    onStopSpeaking: () -> Unit
) {
    var selectedTone by remember { mutableIntStateOf(0) }
    val profileLore = DexProfiles.forEntry(species)?.lore
    val tones = if (profileLore == null) listOf("Science", "Legend", "Story") else emptyList()
    val noteText = profileLore ?: when (selectedTone) {
        0 -> species.lore.scientific
        1 -> species.lore.folklore
        else -> species.lore.poetic
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (tones.isNotEmpty()) Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tones.forEachIndexed { index, label ->
                FilterChip(
                    selected = selectedTone == index,
                    onClick = {
                        if (isSpeaking) onStopSpeaking()
                        selectedTone = index
                    },
                    label = { Text(label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(
            text = noteText,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )

        Button(
            onClick = {
                if (isSpeaking) onStopSpeaking() else onSpeak("${species.commonName}. $noteText")
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("voice_readout_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isSpeaking) DangerRed else CobaltBlue,
                contentColor = Color.White
            )
        ) {
            Icon(
                imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.Filled.VolumeUp,
                contentDescription = null
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isSpeaking) "Stop Reading" else "Listen Aloud",
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
