package com.tejasnair.apollo.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** How far a search has grown out of its button, from 0 to 1. */
@Stable
internal class SearchGrowth(isOpen: Boolean) {
    private val progress = Animatable(if (isOpen) 1f else 0f)

    /** Where it is heading. */
    var isOpen = isOpen
        private set

    val value: Float get() = progress.value
    val isClosed by derivedStateOf { progress.value == 0f }

    suspend fun moveTo(isOpen: Boolean) {
        this.isOpen = isOpen
        progress.animateTo(if (isOpen) 1f else 0f, spring(dampingRatio = 1f, stiffness = 260f))
    }
}

@Composable
internal fun rememberSearchGrowth(isOpen: Boolean): SearchGrowth = remember { SearchGrowth(isOpen) }

/** The left edge of the search, which starts as a circle at the right end and grows to the whole width. */
internal fun searchLeft(width: Float, height: Float, progress: Float): Float =
    ((width - height) * (1f - progress)).coerceAtLeast(0f)

/** How visible what is behind the search is. It is gone before the search reaches it. */
internal fun searchCovers(progress: Float): Float = (1f - progress * 2f).coerceIn(0f, 1f)

/** How visible the search's words are, once there is room for them. */
internal fun searchWords(progress: Float): Float = ((progress - 0.55f) / 0.45f).coerceIn(0f, 1f)

private class SearchShape(private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Rounded(
        RoundRect(
            left = searchLeft(size.width, size.height, progress),
            top = 0f,
            right = size.width,
            bottom = size.height,
            cornerRadius = CornerRadius(size.height / 2)
        )
    )
}

/**
 * A round search button that grows to the left into a search box, and shrinks back when it is closed. It takes
 * the whole width either way, and only the part that has grown is shown, so nothing is laid out as it moves.
 */
@Composable
internal fun ExpandingSearch(
    isOpen: Boolean,
    growth: SearchGrowth,
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    onToggle: () -> Unit
) {
    val colours = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }
    val outline by animateColorAsState(
        targetValue = if (isFocused) colours.primary else colours.outlineVariant,
        label = "searchOutline"
    )
    // Closing clears the search, but its words stay while they fade
    val shownQuery = holdWhileClosing(isCurrent = isOpen, value = query)

    LaunchedEffect(isOpen) {
        // Not when coming back to a page whose search was left open
        if (isOpen && !growth.isOpen) focusRequester.requestFocus()
        growth.moveTo(isOpen)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .graphicsLayer {
                shape = SearchShape(growth.value)
                clip = true
            }
            .drawBehind {
                val left = searchLeft(size.width, size.height, growth.value)
                // As see-through as the other round buttons until it opens
                drawRect(colours.surface.copy(alpha = between(0.8f, 1f, growth.value)))
                // Twice as wide as it looks, as the outer half is clipped away
                drawRoundRect(
                    color = outline,
                    topLeft = Offset(left, 0f),
                    size = Size(size.width - left, size.height),
                    cornerRadius = CornerRadius(size.height / 2),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
    ) {
        if (isOpen || !growth.isClosed) {
            BasicTextField(
                value = shownQuery,
                onValueChange = onQueryChange,
                enabled = isOpen,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colours.onSurface),
                cursorBrush = SolidColor(colours.primary),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = 48.dp)
                    .focusRequester(focusRequester)
                    .onFocusChanged { isFocused = it.isFocused }
                    .semantics { contentDescription = placeholder }
                    .clipToBounds() // A long search would go under the button on its way
                    .graphicsLayer {
                        alpha = searchWords(growth.value)
                        translationX = size.width * (1f - growth.value) // Along with the left edge
                    },
                decorationBox = { field ->
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 20.dp)
                    ) {
                        if (shownQuery.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.labelMedium,
                                color = colours.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        field()
                    }
                }
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onToggle)
        ) {
            MorphIcon(
                icon = if (isOpen) CloseIcon else SearchIcon,
                contentDescription = if (isOpen) "Close search" else "Search library",
                tint = colours.onBackground,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
