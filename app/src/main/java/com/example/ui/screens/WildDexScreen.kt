package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.AppConfig
import com.example.R
import com.example.data.models.SpeciesEntry
import com.example.ui.components.AiEngineBadge
import com.example.ui.components.CreatureThumbnail
import com.example.ui.components.ElasticBottomOverscrollContainer
import com.example.ui.components.RarityBadge
import com.example.ui.components.WildDexTopBar
import com.example.ui.theme.*
import com.example.ui.viewmodel.CollectionFilter
import com.example.ui.viewmodel.CollectionSort
import com.example.ui.viewmodel.UiState

@Composable
fun WildDexScreen(
    creaturesState: UiState<List<SpeciesEntry>>,
    filteredCreatures: List<SpeciesEntry>,
    searchQuery: String,
    selectedFilter: CollectionFilter,
    sortMode: CollectionSort,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (CollectionFilter) -> Unit,
    onSortChange: (CollectionSort) -> Unit,
    onClearFilters: () -> Unit,
    onRetryLoad: () -> Unit,
    onCreatureClick: (String) -> Unit,
    onToggleFavorite: (SpeciesEntry) -> Unit,
    onGoToScanner: () -> Unit,
    onTrySample: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allCreatures = (creaturesState as? UiState.Success)?.data ?: emptyList()
    val favoritesCount = allCreatures.count { it.favorite }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        WildDexTopBar(
            title = AppConfig.MY_COLLECTION_NAME,
            subtitle = "${allCreatures.size} caught • $favoritesCount favorites",
            onSettingsClick = onOpenSettings
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            val showCollectionControls = creaturesState is UiState.Success && allCreatures.isNotEmpty()
            if (showCollectionControls) {
                // Search & Filter Controls always visible at point of need (Rule 6)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wilddex_search_input"),
                    placeholder = { Text("Search by animal, species, or habitat") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CollectionFilter.entries, key = { it.name }) { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { onFilterChange(filter) },
                            label = { Text(filter.label) },
                            leadingIcon = if (filter == CollectionFilter.FAVORITES) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = null,
                                        tint = ElectricGoldDark,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Sort Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Showing ${filteredCreatures.size} of ${allCreatures.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CollectionSort.entries.forEach { sort ->
                            val selected = sortMode == sort
                            FilterChip(
                                selected = selected,
                                onClick = { onSortChange(sort) },
                                label = { Text(sort.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            when (creaturesState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = WildDexCrimson)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Opening your ${AppConfig.APP_NAME}...",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }

                is UiState.Error -> {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = DangerRedSoft,
                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Couldn't Load ${AppConfig.APP_NAME}",
                                style = MaterialTheme.typography.titleLarge,
                                color = DangerRed
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = creaturesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onRetryLoad,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("retry_wilddex_load_button")
                                ) {
                                    Text("Retry")
                                }
                                OutlinedButton(
                                    onClick = onGoToScanner,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Go to Scanner")
                                }
                            }
                        }
                    }
                }

                is UiState.Success -> {
                    if (allCreatures.isEmpty()) {
                        val emptyScrollState = rememberScrollState()
                        ElasticBottomOverscrollContainer(
                            canOverscrollBottom = { !emptyScrollState.canScrollForward },
                            testTag = "wilddex_bottom_overscroll_container",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(emptyScrollState)
                            ) {
                                EmptyCollectionCard(
                                    onGoToScanner = onGoToScanner,
                                    onTrySample = onTrySample
                                )
                            }
                        }
                    } else if (filteredCreatures.isEmpty()) {
                        val filteredEmptyScrollState = rememberScrollState()
                        ElasticBottomOverscrollContainer(
                            canOverscrollBottom = { !filteredEmptyScrollState.canScrollForward },
                            testTag = "wilddex_bottom_overscroll_container",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(filteredEmptyScrollState)
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp),
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "No Creatures Match That Filter",
                                            style = MaterialTheme.typography.titleLarge,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Clear your search or switch filters to see all ${allCreatures.size} creatures in your ${AppConfig.APP_NAME}.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Button(
                                            onClick = onClearFilters,
                                            modifier = Modifier.testTag("clear_filters_button")
                                        ) {
                                            Text("Clear Filters")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val listState = rememberLazyListState()
                        ElasticBottomOverscrollContainer(
                            canOverscrollBottom = { !listState.canScrollForward },
                            testTag = "wilddex_bottom_overscroll_container",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("wilddex_creature_list"),
                                contentPadding = PaddingValues(bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(filteredCreatures, key = { it.id }) { species ->
                                    WildDexCreatureCard(
                                        species = species,
                                        onClick = { onCreatureClick(species.id) },
                                        onToggleFavorite = { onToggleFavorite(species) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCollectionCard(
    onGoToScanner: () -> Unit,
    onTrySample: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_wilddex),
                contentDescription = "Empty ${AppConfig.APP_NAME} explorer illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Your ${AppConfig.APP_NAME} Is Ready!",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Scan an animal photo or meet a starter creature to catch your first ${AppConfig.APP_NAME} entry.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onGoToScanner,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_go_to_scanner_button")
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Go to Scanner")
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onTrySample,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("empty_try_sample_button")
            ) {
                Icon(Icons.Filled.Pets, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Try Sample Creature")
            }
        }
    }
}

@Composable
private fun WildDexCreatureCard(
    species: SpeciesEntry,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("creature_card_${species.speciesKey}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CreatureThumbnail(
                species = species,
                modifier = Modifier.size(72.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = species.commonName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Text(
                    text = species.scientificName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RarityBadge(
                        rarity = species.rarityTier,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    species.engineSource?.let { source ->
                        AiEngineBadge(
                            source = source,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                    Text(
                        text = species.displayHabitat,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("favorite_toggle_${species.speciesKey}")
            ) {
                Icon(
                    imageVector = if (species.favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = if (species.favorite) "Remove ${species.commonName} from Favorites" else "Add ${species.commonName} to Favorites",
                    tint = if (species.favorite) ElectricGoldDark else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
