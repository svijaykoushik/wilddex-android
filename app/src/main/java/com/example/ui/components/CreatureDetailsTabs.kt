package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.example.ui.theme.WildDexCrimson
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private enum class TabGestureOwner {
    Undecided,
    TabPager,
    ParentCreaturePager
}

private class TabGestureTracker {
    var owner: TabGestureOwner = TabGestureOwner.Undecided
    var accumulatedTabConsumedX: Float = 0f

    fun reset() {
        owner = TabGestureOwner.Undecided
        accumulatedTabConsumedX = 0f
    }
}

/**
 * Coordinates horizontal swipe gestures between the nested tab [PagerState] and the outer
 * creature-card [androidx.compose.foundation.pager.HorizontalPager].
 *
 * - Swipes that can advance or rewind tabs are owned exclusively by the tab pager, consuming
 *   any leftover boundary drag/fling so a single tab swipe never accidentally flips creatures.
 * - Swipes starting at the first tab (swiping right) or last tab (swiping left) pass directly
 *   through to the parent creature pager (and its elastic overscroll container).
 */
@Composable
internal fun Modifier.tabSwipeGestureGuard(
    tabPagerState: PagerState
): Modifier {
    val density = LocalDensity.current
    val slopEpsilonPx = remember(density) { with(density) { 4.dp.toPx() } }
    val currentTabPagerState by rememberUpdatedState(tabPagerState)
    val tracker = remember { TabGestureTracker() }

    return this
        .pointerInput(Unit) {
            awaitPointerEventScope {
                var wasAnyPressed = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val anyPressed = event.changes.any { it.pressed }
                    if (anyPressed && !wasAnyPressed) {
                        tracker.reset()
                    }
                    wasAnyPressed = anyPressed
                }
            }
        }
        .nestedScroll(
            remember(slopEpsilonPx) {
                object : NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        if (source != NestedScrollSource.UserInput) return Offset.Zero

                        val state = currentTabPagerState
                        if (abs(consumed.x) > 0f) {
                            tracker.accumulatedTabConsumedX += consumed.x
                        }

                        if (tracker.owner == TabGestureOwner.Undecided) {
                            val meaningfulTabScroll =
                                abs(tracker.accumulatedTabConsumedX) > slopEpsilonPx
                            if (meaningfulTabScroll) {
                                tracker.owner = TabGestureOwner.TabPager
                            } else if (abs(available.x) > 0.5f) {
                                val atStartGoingRight =
                                    available.x > 0f &&
                                        state.currentPage == 0 &&
                                        state.currentPageOffsetFraction <= 0.02f
                                val atEndGoingLeft =
                                    available.x < 0f &&
                                        state.currentPage == state.pageCount - 1 &&
                                        state.currentPageOffsetFraction >= -0.02f
                                tracker.owner = if (atStartGoingRight || atEndGoingLeft) {
                                    TabGestureOwner.ParentCreaturePager
                                } else {
                                    TabGestureOwner.TabPager
                                }
                            }
                        }

                        return when (tracker.owner) {
                            TabGestureOwner.TabPager -> Offset(available.x, 0f)
                            TabGestureOwner.ParentCreaturePager,
                            TabGestureOwner.Undecided -> Offset.Zero
                        }
                    }

                    override suspend fun onPostFling(
                        consumed: Velocity,
                        available: Velocity
                    ): Velocity {
                        return when (tracker.owner) {
                            TabGestureOwner.TabPager -> Velocity(available.x, 0f)
                            TabGestureOwner.ParentCreaturePager -> Velocity.Zero
                            TabGestureOwner.Undecided -> {
                                val state = currentTabPagerState
                                val atStartFlingRight =
                                    available.x > 0f &&
                                        state.currentPage == 0 &&
                                        state.currentPageOffsetFraction <= 0.02f &&
                                        abs(tracker.accumulatedTabConsumedX) <= slopEpsilonPx
                                val atEndFlingLeft =
                                    available.x < 0f &&
                                        state.currentPage == state.pageCount - 1 &&
                                        state.currentPageOffsetFraction >= -0.02f &&
                                        abs(tracker.accumulatedTabConsumedX) <= slopEpsilonPx
                                if (atStartFlingRight || atEndFlingLeft) {
                                    Velocity.Zero
                                } else {
                                    Velocity(available.x, 0f)
                                }
                            }
                        }
                    }
                }
            }
        )
}

private class TabBoundsHolder {
    var bounds: List<Pair<Int, Int>> = emptyList()
}

/**
 * Full-width creature-card tab bar that measures each tab label's exact shaped width and
 * distributes remaining horizontal padding equally across tabs so no label is ever clipped,
 * while synchronizing the active underline indicator with [pagerState].
 */
@Composable
internal fun CreatureDetailsTabBar(
    tabs: List<String>,
    pagerState: PagerState,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val scrollState = rememberScrollState()
    val boundsHolder = remember(tabs) { TabBoundsHolder() }
    val tabTextStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)

    LaunchedEffect(pagerState.currentPage) {
        if (scrollState.maxValue > 0 && pagerState.currentPage in boundsHolder.bounds.indices) {
            val (tabX, tabWidth) = boundsHolder.bounds[pagerState.currentPage]
            val viewportWidth = scrollState.viewportSize
            if (viewportWidth > 0) {
                val targetScroll = (tabX + tabWidth / 2 - viewportWidth / 2)
                    .coerceIn(0, scrollState.maxValue)
                scrollState.animateScrollTo(targetScroll)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("details_tab_bar")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val viewportWidthPx = constraints.maxWidth
            val minTouchSizePx = with(density) { 48.dp.roundToPx() }
            val minHorizontalPaddingPx = with(density) { 6.dp.roundToPx() }
            val indicatorHeightPx = with(density) { 3.dp.roundToPx() }
            val indicatorInsetPx = with(density) { 6.dp.roundToPx() }

            Layout(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .selectableGroup(),
                content = {
                    tabs.forEachIndexed { index, title ->
                        val selected = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = selected,
                                    onClick = { onTabSelected(index) },
                                    role = Role.Tab
                                )
                                .padding(horizontal = 6.dp, vertical = 12.dp)
                                .testTag("details_tab_${title.lowercase().replace(" ", "_")}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                style = tabTextStyle,
                                color = if (selected) {
                                    WildDexCrimson
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .height(3.dp)
                            .background(
                                color = WildDexCrimson,
                                shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                            )
                            .testTag("details_tab_indicator")
                    )
                }
            ) { measurables, constraints ->
                val tabMeasurables = measurables.subList(0, tabs.size)
                val indicatorMeasurable = measurables[tabs.size]

                val naturalWidths = tabs.map { title ->
                    val measured = textMeasurer.measure(
                        text = title,
                        style = tabTextStyle,
                        maxLines = 1
                    )
                    // Add 2px safety margin for subpixel text layout rounding across font scales
                    maxOf(minTouchSizePx, measured.size.width + minHorizontalPaddingPx * 2 + 2)
                }

                val sumNatural = naturalWidths.sum()
                val tabWidths = if (sumNatural <= viewportWidthPx && tabs.isNotEmpty()) {
                    val extra = viewportWidthPx - sumNatural
                    val baseExtra = extra / tabs.size
                    val remainder = extra % tabs.size
                    naturalWidths.mapIndexed { index, natural ->
                        natural + baseExtra + if (index < remainder) 1 else 0
                    }
                } else {
                    naturalWidths
                }

                val tabHeights = tabMeasurables.mapIndexed { index, measurable ->
                    measurable.maxIntrinsicHeight(tabWidths[index])
                }
                val rowHeight = maxOf(minTouchSizePx, tabHeights.maxOrNull() ?: minTouchSizePx)

                val tabPlaceables = tabMeasurables.mapIndexed { index, measurable ->
                    measurable.measure(Constraints.fixed(width = tabWidths[index], height = rowHeight))
                }

                val offsets = IntArray(tabs.size)
                var runningX = 0
                for (i in tabs.indices) {
                    offsets[i] = runningX
                    runningX += tabWidths[i]
                }

                boundsHolder.bounds = tabs.indices.map { i -> offsets[i] to tabWidths[i] }

                val exactPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, (tabs.size - 1).coerceAtLeast(0).toFloat())
                val fromIdx = floor(exactPage).toInt().coerceIn(0, tabs.lastIndex)
                val toIdx = ceil(exactPage).toInt().coerceIn(0, tabs.lastIndex)
                val fraction = exactPage - fromIdx

                val rawX = lerpFloat(offsets[fromIdx].toFloat(), offsets[toIdx].toFloat(), fraction)
                val rawW = lerpFloat(tabWidths[fromIdx].toFloat(), tabWidths[toIdx].toFloat(), fraction)
                val indicatorWidthPx = (rawW.roundToInt() - indicatorInsetPx * 2).coerceAtLeast(12)
                val indicatorXPx = rawX.roundToInt() + ((rawW.roundToInt() - indicatorWidthPx) / 2)

                val indicatorPlaceable = indicatorMeasurable.measure(
                    Constraints.fixed(width = indicatorWidthPx, height = indicatorHeightPx)
                )

                layout(width = runningX, height = rowHeight) {
                    tabPlaceables.forEachIndexed { index, placeable ->
                        placeable.placeRelative(x = offsets[index], y = 0)
                    }
                    indicatorPlaceable.placeRelative(
                        x = indicatorXPx,
                        y = rowHeight - indicatorHeightPx
                    )
                }
            }
        }
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
