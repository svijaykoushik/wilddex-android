package com.example.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.ui.components.ElasticHorizontalOverscrollContainer

@Composable
fun PrimaryTabsPager(
    pagerState: PagerState,
    scannerContent: @Composable () -> Unit,
    wildDexContent: @Composable () -> Unit,
    guideContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    ElasticHorizontalOverscrollContainer(
        canOverscrollStart = { !pagerState.canScrollBackward },
        canOverscrollEnd = { !pagerState.canScrollForward },
        testTag = "primary_overscroll_container",
        modifier = modifier.fillMaxSize()
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            key = { page -> page },
            modifier = Modifier
                .fillMaxSize()
                .testTag("primary_screen_pager")
        ) { page ->
            when (page) {
                0 -> scannerContent()
                1 -> wildDexContent()
                else -> guideContent()
            }
        }
    }
}
