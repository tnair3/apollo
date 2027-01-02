package com.tejasnair.apollo.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.model.Pin
import com.tejasnair.apollo.data.model.coverUri
import com.tejasnair.apollo.ui.components.AlbumGridCorner
import com.tejasnair.apollo.ui.components.COVER_PX
import com.tejasnair.apollo.ui.components.CoverImage
import com.tejasnair.apollo.ui.components.PlaylistCover
import com.tejasnair.apollo.ui.components.PlaylistRowCorner
import com.tejasnair.apollo.ui.components.StyledDropdownItem
import com.tejasnair.apollo.ui.components.VinylPageCorner
import com.tejasnair.apollo.ui.components.VinylSleeve
import com.tejasnair.apollo.ui.components.VinylSleeveCorner
import com.tejasnair.apollo.ui.components.albumCoverKey
import com.tejasnair.apollo.ui.components.playlistCoverKey
import com.tejasnair.apollo.ui.components.rememberCoverFlight
import com.tejasnair.apollo.ui.components.vinylCoverKey
import com.tejasnair.apollo.ui.viewmodel.PinnedItem
import com.tejasnair.apollo.ui.viewmodel.movedPins
import kotlin.math.abs

private val CoverSize = 124.dp
private const val DISC_SHOWING = 0.25f

private val CellSpacing = 6.dp

/** How much larger a pin is while it is held. */
private const val LIFTED = 1.06f

/** Home's pins, side by side. Hold one to drag it along the row, or hold and let go for the option to unpin it. */
@Composable
internal fun PinnedRow(
    items: List<PinnedItem>,
    onOpen: (PinnedItem) -> Unit,
    onReorder: (List<Pin>) -> Unit,
    onUnpin: (PinnedItem) -> Unit
) {
    val listState = rememberLazyListState()
    val spacing = with(LocalDensity.current) { CellSpacing.toPx() }

    // While a pin is dragged, the row shows its draft. The new order is only saved on release
    val order = remember(listState, spacing) {
        ListDrag<PinnedItem>(
            // Vinyls are wider than the rest
            spaceOf = { key -> listState.layoutInfo.visibleItemsInfo.find { it.key == key }?.let { it.size + spacing } },
            keyOf = { it.key }
        )
    }
    val drag = rememberRowDrag(listState, order, scrollFrom = 40.dp)
    LaunchedEffect(items) { order.clear() }

    // A pin's details can change while there is a draft, or it can go
    val shown = order.draft?.let { draft ->
        val latest = items.associateBy { it.key }
        draft.mapNotNull { latest[it.key] }
    } ?: items

    /** Moves a pin without dragging, for screen readers. Returns whether it could. */
    fun move(from: Int, to: Int): Boolean {
        val moved = movedPins(shown.map { it.pin }, from, to) ?: return false
        // The row would otherwise follow the pin that was first, and leave a new first one out of sight
        listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        order.show(shown.toMutableList().apply { add(to, removeAt(from)) })
        onReorder(moved)
        return true
    }

    LazyRow(
        state = listState,
        userScrollEnabled = drag.key == null,
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(CellSpacing)
    ) {
        itemsIndexed(shown, key = { _, item -> item.key }) { place, item ->
            PinnedCell(
                item = item,
                onOpen = { onOpen(item) },
                onUnpin = { onUnpin(item) },
                onMoveLeft = if (place == 0) null else ({ move(place, place - 1) }),
                onMoveRight = if (place == shown.lastIndex) null else ({ move(place, place + 1) }),
                onDragStart = {
                    order.start(shown, item)
                    drag.start(item.key)
                },
                onDrag = drag::move,
                onDragEnd = {
                    drag.end()
                    order.end()?.let { moved -> onReorder(moved.map { it.pin }) }
                },
                modifier = Modifier
                    .then(if (drag.isRaised(item.key)) Modifier else Modifier.animateItem())
                    .draggedBy(drag, item.key, isSideways = true)
            )
        }
    }
}

private val PinnedItem.key: String get() = with(pin) { "$type/$itemId/$albumArtist" }

@Composable
private fun PinnedCell(
    item: PinnedItem,
    onOpen: () -> Unit,
    onUnpin: () -> Unit,
    onMoveLeft: (() -> Boolean)?,
    onMoveRight: (() -> Boolean)?,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    var isHeld by remember { mutableStateOf(false) }
    val lift by animateFloatAsState(if (isHeld) LIFTED else 1f, label = "pinLift")
    val isVinyl = item is PinnedItem.OfVinyl
    val width = if (isVinyl) CoverSize * (1f + DISC_SHOWING) else CoverSize

    val holdToDrag = rememberHoldToDrag(
        onHold = { isHeld = it },
        onDragStart = onDragStart,
        onDrag = { distance -> onDrag(distance * lift) }, // Measured by the pin itself, which is larger
        onDragEnd = onDragEnd,
        onLetGo = { showMenu = true }
    )

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = lift
                    scaleY = lift
                }
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClickLabel = if (item is PinnedItem.OfSong) "Show options" else "Open", onClick = onOpen)
                .then(holdToDrag)
                .semantics {
                    onLongClick(label = "Unpin") { showMenu = true; true }
                    customActions = buildList {
                        if (onMoveLeft != null) add(CustomAccessibilityAction("Move left", onMoveLeft))
                        if (onMoveRight != null) add(CustomAccessibilityAction("Move right", onMoveRight))
                    }
                }
                .padding(6.dp)
                .width(width)
        ) {
            PinnedCover(item)
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp)
            )
            Text(
                text = item.pin.type.name.lowercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(top = 3.dp)
            )
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            StyledDropdownItem(R.drawable.pin, "Unpin") {
                showMenu = false
                onUnpin()
            }
        }
    }
}

/**
 * Drags something sideways once it has been held for a moment. [onLetGo] is for when it is held and let go without moving.
 * [onDrag] is given each distance moved.
 */
@Composable
private fun rememberHoldToDrag(
    onHold: (isHeld: Boolean) -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onLetGo: () -> Unit
): Modifier {
    // The gesture outlives this composition, so it calls whatever was passed in most recently
    val hold by rememberUpdatedState(onHold)
    val start by rememberUpdatedState(onDragStart)
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onDragEnd)
    val letGo by rememberUpdatedState(onLetGo)
    val haptics = LocalHapticFeedback.current

    // The pin can go while it is still held
    var isDragging by remember { mutableStateOf(false) }
    fun stop() {
        hold(false)
        if (isDragging) end()
        isDragging = false
    }
    DisposableEffect(Unit) { onDispose { stop() } }

    return Modifier.pointerInput(Unit) {
        var distance = 0f
        detectDragGesturesAfterLongPress(
            onDragStart = {
                distance = 0f
                hold(true)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            },
            onDrag = { change, moved ->
                change.consume()
                distance += moved.x
                if (isDragging) {
                    drag(moved.x)
                } else if (abs(distance) > viewConfiguration.touchSlop) {
                    isDragging = true
                    start()
                    drag(distance)
                }
            },
            onDragEnd = {
                val hasMoved = isDragging
                stop()
                if (!hasMoved) letGo()
            },
            onDragCancel = { stop() }
        )
    }
}

/** Songs are round, and the rest look as they do in the library, so their covers can move to their pages. */
@Composable
private fun PinnedCover(item: PinnedItem) {
    when (item) {
        is PinnedItem.OfSong -> CoverPicture(item.song.songArtUri, Modifier.size(CoverSize).clip(CircleShape))

        is PinnedItem.OfAlbum -> {
            val key = albumCoverKey(item.album.album, item.album.albumArtists)
            val flight = rememberCoverFlight(key, corner = AlbumGridCorner, otherCorner = PageCoverCorner)
            CoverPicture(
                path = item.album.coverUri,
                modifier = flight.modifier.size(CoverSize).clip(RoundedCornerShape(flight.corner))
            )
        }

        is PinnedItem.OfPlaylist -> {
            val key = playlistCoverKey(item.playlist.playlist.playlistId)
            val flight = rememberCoverFlight(key, corner = PlaylistRowCorner, otherCorner = PageCoverCorner)
            PlaylistCover(
                summary = item.playlist,
                modifier = flight.modifier.size(CoverSize).clip(RoundedCornerShape(flight.corner))
            )
        }

        is PinnedItem.OfVinyl -> {
            val key = vinylCoverKey(item.vinyl.vinyl.vinylId)
            val flight = rememberCoverFlight(key, corner = VinylSleeveCorner, otherCorner = VinylPageCorner)
            VinylSleeve(
                cover = item.vinyl.vinyl.coverArtUri,
                discShowing = DISC_SHOWING,
                corner = flight.corner,
                flight = flight.modifier,
                modifier = Modifier.width(CoverSize * (1f + DISC_SHOWING))
            )
        }
    }
}

@Composable
private fun CoverPicture(path: String?, modifier: Modifier) {
    CoverImage(
        path = path,
        loadSize = COVER_PX,
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)
    )
}
