package com.tejasnair.apollo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.tejasnair.apollo.R
import kotlin.math.roundToInt

/** How wide a space is in the title's font, compared to its size. */
private const val SPACE_WIDTH = 0.293f

/** What a library tab is sorted by, and which way round. */
data class LibrarySort(val option: SortOption, val ascending: Boolean = true)

/** Such as "1 song" or "12 songs". */
fun countOf(number: Int, noun: String): String = if (number == 1) "1 $noun" else "$number ${noun}s"

/** A title such as "your songs", whose last word changes with the tab. */
@Composable
internal fun TabTitle(start: String, words: List<String>, place: () -> TabPlace, page: Int) {
    val style = MaterialTheme.typography.displaySmall
    val colour = MaterialTheme.colorScheme.onBackground
    Layout(
        content = {
            Text(start, style = style, color = colour)
            SwipeBetween(place, words.size, page, slide = 22.dp, keepsWidth = true) { Text(words[it], style = style, color = colour) }
        }
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val (first, last) = measurables.map { it.measure(loose) }
        val space = (style.fontSize.toPx() * SPACE_WIDTH).roundToInt()
        // On two lines if the text is too large to fit on one
        val fits = first.width + space + last.width <= constraints.maxWidth
        val width = if (fits) first.width + space + last.width else maxOf(first.width, last.width)
        layout(constraints.constrainWidth(width), if (fits) maxOf(first.height, last.height) else first.height + last.height) {
            first.place(0, 0)
            if (fits) last.place(first.width + space, 0) else last.place(0, first.height)
        }
    }
}

/** A tab's main button, such as Shuffle. */
internal class TabAction(val iconRes: Int, val label: String, val onClick: () -> Unit)

/** What a tab is sorted by, and what it can be. */
internal class TabSort(val sort: LibrarySort, val options: List<SortOption>, val onSort: (LibrarySort) -> Unit)

/**
 * The row under the library's tabs: how many items there are, then the tab's buttons. Each list has one for
 * every tab, or null where a tab doesn't have that button. They change into each other as [place] moves.
 */
@Composable
internal fun LibraryBar(
    counts: List<String>,
    actions: List<TabAction?>,
    sorts: List<TabSort?>,
    place: () -> TabPlace,
    page: Int,
    modifier: Modifier = Modifier
) {
    fun showsAction() = place().presence { actions[it] != null }
    fun showsSort() = place().presence { sorts[it] != null }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 20.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SwipeBetween(place, counts.size, page, Modifier.weight(1f).padding(end = 6.dp)) {
            Text(
                text = counts[it],
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        ActionPill(actions, place, page, ::showsAction)
        // The space between the two goes when either does
        Spacer(Modifier.width(6.dp).shrunkTo { minOf(showsAction(), showsSort()) })
        SortPill(sorts, place, page, ::showsSort)
    }
}

/** Lays something out at part of its width, from its middle. */
private fun Modifier.shrunkTo(amount: () -> Float): Modifier = layout { measurable, constraints ->
    val whole = measurable.measure(constraints)
    val width = (whole.width * amount()).roundToInt()
    layout(width, whole.height) { whole.place((width - whole.width) / 2, 0) }
}

/** A button with no width still has a place on the screen, which screen readers would stop at. */
private fun Modifier.hiddenFromReadersIf(isHidden: Boolean): Modifier =
    if (isHidden) clearAndSetSemantics { } else this

/** The current tab's main button. It changes width as its icon and label swap, and shrinks away on a tab without one. */
@Composable
private fun ActionPill(actions: List<TabAction?>, place: () -> TabPlace, page: Int, presence: () -> Float) {
    val action = actions[page]
    SwipeBetween(
        place = place,
        pages = actions.size,
        page = page,
        isCentred = true,
        modifier = Modifier
            .graphicsLayer {
                alpha = presence()
                shape = CircleShape
                clip = true
            }
            .background(MaterialTheme.colorScheme.primary)
            .hiddenFromReadersIf(action == null)
            .clickable(enabled = action != null, role = Role.Button) { action?.onClick() }
            .heightIn(min = 44.dp)
    ) { index ->
        actions[index]?.let {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 14.dp, end = 16.dp)
            ) {
                val colour = MaterialTheme.colorScheme.onPrimary
                Icon(painterResource(it.iconRes), null, Modifier.size(18.dp), tint = colour)
                Spacer(Modifier.width(8.dp))
                Text(it.label, style = MaterialTheme.typography.labelLarge, color = colour, maxLines = 1)
            }
        }
    }
}

/** Shows what the tab is sorted by, and opens a menu to change it. */
@Composable
private fun SortPill(sorts: List<TabSort?>, place: () -> TabPlace, page: Int, presence: () -> Float) {
    var showMenu by remember { mutableStateOf(false) }
    // A tab without one keeps the last one's label, for while the button leaves
    fun sortOf(index: Int) = sorts[index] ?: sorts.last { it != null }!!
    val current = sortOf(page)
    val sort = current.sort
    val options = current.options
    val onSort = current.onSort
    val direction = if (sort.ascending) "Ascending" else "Descending"
    val directionIcon = if (sort.ascending) AscendingIcon else DescendingIcon

    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .graphicsLayer {
                    alpha = presence()
                    shape = CircleShape
                    clip = true
                }
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .hiddenFromReadersIf(sorts[page] == null)
                .clickable(enabled = sorts[page] != null, role = Role.Button) { showMenu = true }
                .semantics { contentDescription = "Sort by ${sort.option.label}, $direction" }
                .shrunkTo(presence)
                .heightIn(min = 44.dp)
                .padding(horizontal = 14.dp)
        ) {
            MorphIcon(directionIcon, null, MaterialTheme.colorScheme.onBackground, Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            SwipeBetween(place, sorts.size, page) {
                Text(
                    text = sortOf(it).sort.option.shortLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1
                )
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.width(244.dp)
        ) {
            StyledDropdownItem(
                label = direction,
                tint = MaterialTheme.colorScheme.primary,
                onClick = { onSort(sort.copy(ascending = !sort.ascending)) }
            ) {
                MorphIcon(directionIcon, null, MaterialTheme.colorScheme.primary, Modifier.size(16.dp))
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            options.forEach { option ->
                StyledDropdownItem(
                    icon = option.iconRes,
                    label = option.label,
                    tint = if (option == sort.option) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    isSelected = option == sort.option,
                    onClick = {
                        onSort(sort.copy(option = option))
                        showMenu = false
                    }
                )
            }
        }
    }
}

/** A search box. It opens the keyboard straight away unless [focusOnOpen] is false. */
@Composable
fun LibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    focusOnOpen: Boolean = true
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (focusOnOpen) focusRequester.requestFocus() }

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.labelMedium) },
        singleLine = true,
        shape = CircleShape,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedContainerColor = MaterialTheme.colorScheme.surface
        ),
        leadingIcon = { Icon(painterResource(R.drawable.search), null, Modifier.size(20.dp)) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(painterResource(R.drawable.close), "Clear", Modifier.size(20.dp))
                }
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
    )
}
