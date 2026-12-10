package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppConfig
import com.example.data.models.SpeciesEntry
import com.example.ui.components.ElasticHorizontalOverscrollContainer
import com.example.ui.components.WildDexTopBar
import com.example.ui.theme.WildDexCrimson
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.WildDexViewModel
import com.example.util.VoiceNarrator

internal fun resolveCreatureDeckIds(
    initialCreatureId: String,
    filteredCreatures: List<SpeciesEntry>,
    creaturesState: UiState<List<SpeciesEntry>>,
    hasDirectMatch: Boolean = false
): List<String> {
    if (initialCreatureId == WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID) {
        return listOf(WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID)
    }
    val filteredIds = filteredCreatures.map { it.id }.filter { it.isNotBlank() }
    if (initialCreatureId in filteredIds) {
        return filteredIds
    }
    val allIds = (creaturesState as? UiState.Success)?.data
        ?.map { it.id }
        ?.filter { it.isNotBlank() }
        .orEmpty()
    if (initialCreatureId in allIds) {
        return allIds
    }
    if (hasDirectMatch && initialCreatureId.isNotBlank()) {
        return listOf(initialCreatureId)
    }
    return emptyList()
}

@Composable
fun DetailsPagerScreen(
    initialCreatureId: String,
    creaturesState: UiState<List<SpeciesEntry>>,
    filteredCreatures: List<SpeciesEntry>,
    onResolveSpecies: (String) -> SpeciesEntry?,
    onBack: () -> Unit,
    onGoToScanner: () -> Unit,
    onCatchCreature: (SpeciesEntry) -> Unit,
    onToggleFavorite: (SpeciesEntry) -> Unit,
    onRenameCreature: (SpeciesEntry, String) -> Unit,
    onReleaseCreature: (SpeciesEntry) -> Unit,
    onOpenSettings: () -> Unit,
    isActionInProgress: Boolean = false,
    onEnsureCreatureLoaded: (suspend (String) -> SpeciesEntry?)? = null,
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

    var directLoadedSpecies by remember(initialCreatureId) { mutableStateOf<SpeciesEntry?>(null) }
    val resolveSpecies: (String) -> SpeciesEntry? = { id ->
        onResolveSpecies(id) ?: directLoadedSpecies?.takeIf { it.id == id }
    }

    var deckIds by remember(initialCreatureId) {
        mutableStateOf(
            resolveCreatureDeckIds(
                initialCreatureId = initialCreatureId,
                filteredCreatures = filteredCreatures,
                creaturesState = creaturesState,
                hasDirectMatch = resolveSpecies(initialCreatureId) != null
            )
        )
    }

    var isResolvingCreature by remember(initialCreatureId) {
        mutableStateOf(
            deckIds.isEmpty() &&
                onEnsureCreatureLoaded != null &&
                initialCreatureId != WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID
        )
    }

    LaunchedEffect(initialCreatureId, onEnsureCreatureLoaded) {
        if (initialCreatureId == WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID ||
            onEnsureCreatureLoaded == null
        ) {
            isResolvingCreature = false
            return@LaunchedEffect
        }
        if (deckIds.isEmpty()) {
            isResolvingCreature = true
            directLoadedSpecies = onEnsureCreatureLoaded(initialCreatureId)
        }
        isResolvingCreature = false
    }

    LaunchedEffect(initialCreatureId, filteredCreatures, creaturesState, directLoadedSpecies) {
        if (deckIds.isEmpty()) {
            val resolved = resolveCreatureDeckIds(
                initialCreatureId = initialCreatureId,
                filteredCreatures = filteredCreatures,
                creaturesState = creaturesState,
                hasDirectMatch = resolveSpecies(initialCreatureId) != null
            )
            if (resolved.isNotEmpty()) {
                deckIds = resolved
            }
        }
    }

    var targetReleaseSpecies by remember { mutableStateOf<SpeciesEntry?>(null) }
    var targetRenameSpecies by remember { mutableStateOf<SpeciesEntry?>(null) }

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

    if (deckIds.isEmpty()) {
        val isStillLoading = (creaturesState is UiState.Loading || isResolvingCreature) &&
            initialCreatureId != WildDexViewModel.PENDING_DISCOVERY_ROUTE_ID
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            WildDexTopBar(
                title = "Creature Card",
                subtitle = if (isStillLoading) "Loading..." else "Entry not found",
                onSettingsClick = onOpenSettings,
                onBackClick = {
                    voiceNarrator.stop()
                    onBack()
                },
                backLabel = "Back"
            )
            if (isStillLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = WildDexCrimson)
                }
            } else {
                MissingCreatureCard(
                    onBack = {
                        voiceNarrator.stop()
                        onBack()
                    },
                    onGoToScanner = {
                        voiceNarrator.stop()
                        onGoToScanner()
                    }
                )
            }
        }
        return
    }

    val initialPage = remember(initialCreatureId, deckIds) {
        deckIds.indexOf(initialCreatureId).coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { deckIds.size }
    )

    LaunchedEffect(pagerState.currentPage) {
        if (isSpeaking) {
            voiceNarrator.stop()
        }
    }

    val currentIndex = pagerState.currentPage.coerceIn(0, deckIds.lastIndex)
    val currentSpecies = resolveSpecies(deckIds[currentIndex])

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val subtitle = when {
            currentSpecies == null -> "Entry not found"
            currentSpecies.id.isBlank() -> "New Discovery • Not Yet Caught"
            deckIds.size > 1 ->
                "Card ${currentIndex + 1} of ${deckIds.size} • Caught in ${AppConfig.MY_COLLECTION_NAME}"
            else -> "Caught in ${AppConfig.MY_COLLECTION_NAME}"
        }

        WildDexTopBar(
            title = currentSpecies?.commonName ?: "Creature Card",
            subtitle = subtitle,
            onSettingsClick = onOpenSettings,
            onBackClick = {
                voiceNarrator.stop()
                onBack()
            },
            backLabel = "Back"
        )

        ElasticHorizontalOverscrollContainer(
            canOverscrollStart = { !pagerState.canScrollBackward },
            canOverscrollEnd = { !pagerState.canScrollForward },
            testTag = "details_overscroll_container",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                key = { index -> deckIds[index] },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("creature_card_pager")
            ) { pageIndex ->
                val pageSpecies = resolveSpecies(deckIds[pageIndex])
                if (pageSpecies == null) {
                    MissingCreatureCard(
                        onBack = {
                            voiceNarrator.stop()
                            onBack()
                        },
                        onGoToScanner = {
                            voiceNarrator.stop()
                            onGoToScanner()
                        }
                    )
                } else {
                    CreatureDetailsBody(
                        species = pageSpecies,
                        isSpeaking = isSpeaking && pagerState.currentPage == pageIndex,
                        isActionInProgress = isActionInProgress,
                        onSpeak = { text -> voiceNarrator.speak(text) },
                        onStopSpeaking = { voiceNarrator.stop() },
                        onCatchCreature = onCatchCreature,
                        onToggleFavorite = onToggleFavorite,
                        onRequestRename = { targetRenameSpecies = pageSpecies },
                        onRequestRelease = { targetReleaseSpecies = pageSpecies },
                        onDiscardDiscovery = {
                            voiceNarrator.stop()
                            onReleaseCreature(pageSpecies)
                        }
                    )
                }
            }
        }
    }
}
