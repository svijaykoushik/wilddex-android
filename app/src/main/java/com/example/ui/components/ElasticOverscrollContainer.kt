package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.tanh

val ElasticOverscrollOffsetKey = SemanticsPropertyKey<Float>("ElasticOverscrollOffset")
var SemanticsPropertyReceiver.elasticOverscrollOffset by ElasticOverscrollOffsetKey

val ElasticVerticalOverscrollOffsetKey = SemanticsPropertyKey<Float>("ElasticVerticalOverscrollOffset")
var SemanticsPropertyReceiver.elasticVerticalOverscrollOffset by ElasticVerticalOverscrollOffsetKey

/**
 * Wraps a horizontal pager with a cross-API-level elastic rubber-band overscroll effect.
 *
 * When the user drags or flicks past [canOverscrollStart] or [canOverscrollEnd], the content
 * stretches elastically with progressive resistance in the swipe direction and springs back
 * smoothly on release without changing the current page.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ElasticHorizontalOverscrollContainer(
    canOverscrollStart: () -> Boolean,
    canOverscrollEnd: () -> Boolean,
    modifier: Modifier = Modifier,
    maxStretchDp: Dp = 64.dp,
    testTag: String = "elastic_overscroll_container",
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val maxStretchPx = remember(density, maxStretchDp) {
        with(density) { maxStretchDp.toPx().coerceAtLeast(1f) }
    }

    val currentCanStart by rememberUpdatedState(canOverscrollStart)
    val currentCanEnd by rememberUpdatedState(canOverscrollEnd)

    val coroutineScope = rememberCoroutineScope()
    val overscrollPx = remember { Animatable(0f) }
    var rawOverscrollDragPx by remember { mutableFloatStateOf(0f) }
    var activeBounceJob by remember { mutableStateOf<Job?>(null) }

    fun dampedOffset(rawPx: Float): Float {
        if (rawPx == 0f) return 0f
        return maxStretchPx * tanh((rawPx / (maxStretchPx * 2.2f)).toDouble()).toFloat()
    }

    fun snapOverscroll(targetPx: Float) {
        activeBounceJob?.cancel()
        activeBounceJob = coroutineScope.launch {
            overscrollPx.snapTo(targetPx)
        }
    }

    fun launchSpringBack() {
        rawOverscrollDragPx = 0f
        activeBounceJob?.cancel()
        activeBounceJob = coroutineScope.launch {
            overscrollPx.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    fun launchBoundaryFlickBounce(direction: Float, velocityX: Float) {
        rawOverscrollDragPx = 0f
        val impulseFraction = (abs(velocityX) / 5000f).coerceIn(0.30f, 0.85f)
        val peakPx = direction * maxStretchPx * impulseFraction
        activeBounceJob?.cancel()
        activeBounceJob = coroutineScope.launch {
            overscrollPx.animateTo(
                targetValue = peakPx,
                animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
            )
            overscrollPx.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    val nestedScrollConnection = remember(maxStretchPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero

                // Pull back symmetrically if the user reverses direction while stretched
                if (rawOverscrollDragPx > 0f && available.x < 0f) {
                    val consumedX = available.x.coerceAtLeast(-rawOverscrollDragPx)
                    rawOverscrollDragPx = (rawOverscrollDragPx + consumedX).coerceAtLeast(0f)
                    snapOverscroll(dampedOffset(rawOverscrollDragPx))
                    return Offset(consumedX, 0f)
                }
                if (rawOverscrollDragPx < 0f && available.x > 0f) {
                    val consumedX = available.x.coerceAtMost(-rawOverscrollDragPx)
                    rawOverscrollDragPx = (rawOverscrollDragPx + consumedX).coerceAtMost(0f)
                    snapOverscroll(dampedOffset(rawOverscrollDragPx))
                    return Offset(consumedX, 0f)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero

                if (available.x > 0.5f && currentCanStart()) {
                    rawOverscrollDragPx += available.x
                    snapOverscroll(dampedOffset(rawOverscrollDragPx))
                    return Offset(available.x, 0f)
                }
                if (available.x < -0.5f && currentCanEnd()) {
                    rawOverscrollDragPx += available.x
                    snapOverscroll(dampedOffset(rawOverscrollDragPx))
                    return Offset(available.x, 0f)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawOverscrollDragPx != 0f || abs(overscrollPx.value) > 0.5f) {
                    launchSpringBack()
                    return Velocity(available.x, 0f)
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val hittingStart = available.x > 250f && currentCanStart()
                val hittingEnd = available.x < -250f && currentCanEnd()
                if (hittingStart || hittingEnd) {
                    val direction = if (hittingStart) 1f else -1f
                    launchBoundaryFlickBounce(direction, available.x)
                    return Velocity(available.x, 0f)
                }
                if (rawOverscrollDragPx != 0f) {
                    launchSpringBack()
                }
                return Velocity.Zero
            }
        }
    }

    val currentOffset = overscrollPx.value
    val stretchFraction = (abs(currentOffset) / maxStretchPx).coerceIn(0f, 1f)
    val edgeAccentColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(nestedScrollConnection)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val allReleased = event.changes.none { it.pressed }
                        if (allReleased && rawOverscrollDragPx != 0f) {
                            launchSpringBack()
                        }
                    }
                }
            }
            .semantics {
                elasticOverscrollOffset = currentOffset
            }
            .testTag(testTag)
    ) {
        CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = currentOffset
                        scaleX = 1f + stretchFraction * 0.035f
                        transformOrigin = if (currentOffset >= 0f) {
                            TransformOrigin(1f, 0.5f)
                        } else {
                            TransformOrigin(0f, 0.5f)
                        }
                    },
                content = content
            )
        }

        if (stretchFraction > 0.02f) {
            ElasticBoundaryEdgeIndicator(
                isLeftEdge = currentOffset > 0f,
                stretchFraction = stretchFraction,
                accentColor = edgeAccentColor,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun ElasticBoundaryEdgeIndicator(
    isLeftEdge: Boolean,
    stretchFraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val maxBulge = 28.dp.toPx() * stretchFraction
        val alpha = 0.20f * stretchFraction
        val height = size.height
        val width = size.width

        val path = Path().apply {
            if (isLeftEdge) {
                moveTo(0f, 0f)
                quadraticTo(maxBulge * 2f, height * 0.5f, 0f, height)
                close()
            } else {
                moveTo(width, 0f)
                quadraticTo(width - maxBulge * 2f, height * 0.5f, width, height)
                close()
            }
        }

        val brush = if (isLeftEdge) {
            Brush.horizontalGradient(
                colors = listOf(accentColor.copy(alpha = alpha), Color.Transparent),
                startX = 0f,
                endX = maxBulge * 2.2f
            )
        } else {
            Brush.horizontalGradient(
                colors = listOf(Color.Transparent, accentColor.copy(alpha = alpha)),
                startX = width - maxBulge * 2.2f,
                endX = width
            )
        }

        drawPath(path = path, brush = brush)

        // Crisp edge glow line at the boundary
        val lineX = if (isLeftEdge) 1.5.dp.toPx() else width - 1.5.dp.toPx()
        drawLine(
            color = accentColor.copy(alpha = 0.45f * stretchFraction),
            start = Offset(lineX, height * 0.15f),
            end = Offset(lineX, height * 0.85f),
            strokeWidth = 3.dp.toPx()
        )
    }
}

/**
 * Wraps vertically scrollable page content with an elastic rubber-band overscroll effect
 * mirroring [ElasticHorizontalOverscrollContainer] at the bottom boundary.
 *
 * When the user drags or flicks past [canOverscrollBottom] (scrolling downward past the bottom
 * edge), the content stretches elastically upward with progressive resistance and springs back
 * smoothly on release, while leaving horizontal swipe navigation completely untouched.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ElasticBottomOverscrollContainer(
    canOverscrollBottom: () -> Boolean,
    modifier: Modifier = Modifier,
    maxStretchDp: Dp = 64.dp,
    testTag: String = "elastic_bottom_overscroll_container",
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val maxStretchPx = remember(density, maxStretchDp) {
        with(density) { maxStretchDp.toPx().coerceAtLeast(1f) }
    }

    val currentCanBottom by rememberUpdatedState(canOverscrollBottom)

    val coroutineScope = rememberCoroutineScope()
    val overscrollPx = remember { Animatable(0f) }
    var rawOverscrollDragPx by remember { mutableFloatStateOf(0f) }
    var activeBounceJob by remember { mutableStateOf<Job?>(null) }

    fun dampedOffset(rawPx: Float): Float {
        if (rawPx == 0f) return 0f
        return maxStretchPx * tanh((rawPx / (maxStretchPx * 2.2f)).toDouble()).toFloat()
    }

    fun snapOverscroll(targetPx: Float) {
        activeBounceJob?.cancel()
        activeBounceJob = coroutineScope.launch {
            overscrollPx.snapTo(targetPx)
        }
    }

    fun launchSpringBack() {
        rawOverscrollDragPx = 0f
        activeBounceJob?.cancel()
        activeBounceJob = coroutineScope.launch {
            overscrollPx.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    fun launchBoundaryFlickBounce(velocityY: Float) {
        rawOverscrollDragPx = 0f
        val impulseFraction = (abs(velocityY) / 5000f).coerceIn(0.30f, 0.85f)
        val peakPx = -maxStretchPx * impulseFraction
        activeBounceJob?.cancel()
        activeBounceJob = coroutineScope.launch {
            overscrollPx.animateTo(
                targetValue = peakPx,
                animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
            )
            overscrollPx.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    val nestedScrollConnection = remember(maxStretchPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero

                // Pull back symmetrically if the user reverses direction while stretched past bottom
                if (rawOverscrollDragPx < 0f && available.y > 0f) {
                    val consumedY = available.y.coerceAtMost(-rawOverscrollDragPx)
                    rawOverscrollDragPx = (rawOverscrollDragPx + consumedY).coerceAtMost(0f)
                    snapOverscroll(dampedOffset(rawOverscrollDragPx))
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero

                if (available.y < -0.5f && currentCanBottom()) {
                    rawOverscrollDragPx += available.y
                    snapOverscroll(dampedOffset(rawOverscrollDragPx))
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawOverscrollDragPx != 0f || abs(overscrollPx.value) > 0.5f) {
                    launchSpringBack()
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val hittingBottom = available.y < -250f && currentCanBottom()
                if (hittingBottom) {
                    launchBoundaryFlickBounce(available.y)
                    return Velocity(0f, available.y)
                }
                if (rawOverscrollDragPx != 0f) {
                    launchSpringBack()
                }
                return Velocity.Zero
            }
        }
    }

    val currentOffset = overscrollPx.value
    val stretchFraction = (abs(currentOffset) / maxStretchPx).coerceIn(0f, 1f)
    val edgeAccentColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(nestedScrollConnection)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val allReleased = event.changes.none { it.pressed }
                        if (allReleased && rawOverscrollDragPx != 0f) {
                            launchSpringBack()
                        }
                    }
                }
            }
            .semantics {
                elasticVerticalOverscrollOffset = currentOffset
            }
            .testTag(testTag)
    ) {
        CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = currentOffset
                        scaleY = 1f + stretchFraction * 0.035f
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    },
                content = content
            )
        }

        if (stretchFraction > 0.02f) {
            ElasticBottomBoundaryEdgeIndicator(
                stretchFraction = stretchFraction,
                accentColor = edgeAccentColor,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun ElasticBottomBoundaryEdgeIndicator(
    stretchFraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val maxBulge = 28.dp.toPx() * stretchFraction
        val alpha = 0.20f * stretchFraction
        val height = size.height
        val width = size.width

        val path = Path().apply {
            moveTo(0f, height)
            quadraticTo(width * 0.5f, height - maxBulge * 2f, width, height)
            close()
        }

        val brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, accentColor.copy(alpha = alpha)),
            startY = height - maxBulge * 2.2f,
            endY = height
        )

        drawPath(path = path, brush = brush)

        // Crisp edge glow line at the bottom boundary
        val lineY = height - 1.5.dp.toPx()
        drawLine(
            color = accentColor.copy(alpha = 0.45f * stretchFraction),
            start = Offset(width * 0.15f, lineY),
            end = Offset(width * 0.85f, lineY),
            strokeWidth = 3.dp.toPx()
        )
    }
}
