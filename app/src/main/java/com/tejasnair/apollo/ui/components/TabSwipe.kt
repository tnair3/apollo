package com.tejasnair.apollo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

// A header shared by several tabs, whose words and buttons turn into the next tab's as it is swiped in.

/** Part of the way from one tab to another. [progress] goes from 0 to 1. */
internal data class TabPlace(val from: Int, val to: Int, val progress: Float)

/** The two tabs that a swipe is between, where a whole number in [position] is a tab. */
internal fun tabPlace(position: Float, lastPage: Int): TabPlace {
    val within = position.coerceIn(0f, lastPage.toFloat())
    val from = floor(within).toInt()
    return TabPlace(from, (from + 1).coerceAtMost(lastPage), within - from)
}

/** How much of something shows that only some tabs have, from 0 to 1. */
internal fun TabPlace.presence(isOn: (page: Int) -> Boolean): Float =
    between(if (isOn(from)) 1f else 0f, if (isOn(to)) 1f else 0f, progress)

/** Where the header is between the tabs. It follows the pages, except when a tap skips over some of them. */
@Stable
internal class TabMover(private val pager: PagerState) {
    private var skip by mutableStateOf<TabPlace?>(null)
    private val skipProgress = Animatable(0f)

    val place: TabPlace
        get() = skip?.copy(progress = skipProgress.value)
            ?: tabPlace(pager.currentPage + pager.currentPageOffsetFraction, pager.pageCount - 1)

    suspend fun goTo(page: Int) {
        val from = pager.currentPage
        if (abs(page - from) <= 1) return pager.animateScrollToPage(page)

        // Straight there, so the header doesn't flick through the tabs in between
        val mine = TabPlace(from, page, 0f)
        skipProgress.snapTo(0f)
        skip = mine
        try {
            coroutineScope {
                launch { skipProgress.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }
                pager.animateScrollToPage(page)
            }
        } finally {
            // Another tap may have taken over
            if (skip === mine) skip = null
        }
    }
}

@Composable
internal fun rememberTabMover(pager: PagerState): TabMover = remember(pager) { TabMover(pager) }

/**
 * Shows each tab's [content], and turns one into the next as [place] moves between them. The two cross over
 * while the width changes from one to the other. [slide] moves them along too. Screen readers only get the
 * one for the current [page].
 *
 * [place] is only read while laying out, so a swipe doesn't rebuild the header with every frame.
 */
@Composable
internal fun SwipeBetween(
    place: () -> TabPlace,
    pages: Int,
    page: Int,
    modifier: Modifier = Modifier,
    slide: Dp = 0.dp,
    isCentred: Boolean = false,
    keepsWidth: Boolean = false,
    content: @Composable (page: Int) -> Unit
) {
    Layout(
        content = {
            repeat(pages) { index ->
                Box(if (index == page) Modifier else Modifier.clearAndSetSemantics { }) { content(index) }
            }
        },
        modifier = modifier
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val shown = measurables.map { it.measure(loose) }
        val now = place()
        val from = shown[now.from]
        val to = shown[now.to]

        val natural = if (keepsWidth) shown.maxOf { it.width }
        else between(from.width.toFloat(), to.width.toFloat(), now.progress).roundToInt()
        val width = constraints.constrainWidth(natural)
        // The same for every tab, so the header doesn't change height on the way
        val height = constraints.constrainHeight(shown.maxOf { it.height })

        layout(width, height) {
            val distance = slide.toPx() * if (now.to < now.from) -1 else 1
            fun show(index: Int, alpha: Float, shift: Float) {
                if (alpha <= 0f) return
                val item = shown[index]
                item.placeWithLayer(
                    x = (if (isCentred) (width - item.width) / 2 else 0) + shift.roundToInt(),
                    y = (height - item.height) / 2
                ) { this.alpha = alpha }
            }
            show(now.from, alpha = leaving(now.progress), shift = -distance * now.progress)
            if (now.to != now.from) show(now.to, alpha = leaving(1f - now.progress), shift = distance * (1f - now.progress))
        }
    }
}

/** Gone a little after halfway, so the two are only on top of each other while both are faint. */
internal fun leaving(progress: Float): Float = (1f - progress / 0.7f).coerceIn(0f, 1f)
