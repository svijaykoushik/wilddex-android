package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.AppConfig
import com.example.data.StarterSpecies
import com.example.ui.components.ElasticBottomOverscrollContainer
import com.example.ui.components.HelpTopicCard
import com.example.ui.components.WildDexTopBar

@Composable
fun GuideScreen(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val categories = remember {
        listOf("All", "Scanner", AppConfig.APP_NAME, "Basics", "Shortcuts", "Details")
    }

    val filteredTopics = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        StarterSpecies.helpTopics.filter { topic ->
            val matchesCat = selectedCategory == "All" || topic.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                topic.title.lowercase().contains(q) ||
                topic.summary.lowercase().contains(q) ||
                topic.steps.any { it.lowercase().contains(q) }
            matchesCat && matchesQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        WildDexTopBar(
            title = "Trainer Field Guide",
            subtitle = "Wildlife scanning & WildDex manual",
            onSettingsClick = onOpenSettings
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 16.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guide_search_input"),
                    placeholder = { Text("Search Field Guide help...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories) { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category) },
                            modifier = Modifier.testTag("guide_category_${category.lowercase()}")
                        )
                    }
                }
            }

            val listState = rememberLazyListState()
            ElasticBottomOverscrollContainer(
                canOverscrollBottom = { !listState.canScrollForward },
                testTag = "guide_bottom_overscroll_container",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("guide_topics_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (filteredTopics.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("No matching help topics", style = MaterialTheme.typography.titleMedium)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        "Clear your search to browse all Field Guide topics.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(
                                        onClick = {
                                            searchQuery = ""
                                            selectedCategory = "All"
                                        }
                                    ) {
                                        Text("Show All Topics")
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredTopics, key = { it.id }) { topic ->
                            HelpTopicCard(topic = topic)
                        }
                    }
                }
            }
        }
    }
}
