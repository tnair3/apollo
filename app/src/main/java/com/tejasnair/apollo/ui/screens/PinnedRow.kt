package com.tejasnair.apollo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.model.coverUri
import com.tejasnair.apollo.ui.components.AlbumGridCorner
import com.tejasnair.apollo.ui.components.PlaylistCover
import com.tejasnair.apollo.ui.components.PlaylistRowCorner
import com.tejasnair.apollo.ui.components.StyledDropdownItem
import com.tejasnair.apollo.ui.components.VinylPageCorner
import com.tejasnair.apollo.ui.components.VinylSleeve
import com.tejasnair.apollo.ui.components.VinylSleeveCorner
import com.tejasnair.apollo.ui.components.albumCoverKey
import com.tejasnair.apollo.ui.components.playlistCoverKey
import com.tejasnair.apollo.ui.components.rememberCoverFlight
import com.tejasnair.apollo.ui.components.rememberCoverRequest
import com.tejasnair.apollo.ui.components.vinylCoverKey
import com.tejasnair.apollo.ui.viewmodel.PinnedItem

private val CoverSize = 124.dp
private const val DISC_SHOWING = 0.25f

/** Home's pins, side by side. Holding one down gives the options to move or unpin it. */
@Composable
internal fun PinnedRow(
    items: List<PinnedItem>,
    onOpen: (PinnedItem) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onUnpin: (PinnedItem) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        itemsIndexed(items, key = { _, item -> with(item.pin) { "$type/$itemId/$albumArtist" } }) { place, item ->
            PinnedCell(
                item = item,
                onOpen = { onOpen(item) },
                onMoveLeft = if (place == 0) null else ({ onMove(place, place - 1) }),
                onMoveRight = if (place == items.lastIndex) null else ({ onMove(place, place + 1) }),
                onUnpin = { onUnpin(item) },
                modifier = Modifier.animateItem()
            )
        }
    }
}

@Composable
private fun PinnedCell(
    item: PinnedItem,
    onOpen: () -> Unit,
    onMoveLeft: (() -> Unit)?,
    onMoveRight: (() -> Unit)?,
    onUnpin: () -> Unit,
    modifier: Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    val isVinyl = item is PinnedItem.OfVinyl
    val width = if (isVinyl) CoverSize * (1f + DISC_SHOWING) else CoverSize

    fun choose(action: () -> Unit) {
        showMenu = false
        action()
    }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .combinedClickable(
                    onClickLabel = if (item is PinnedItem.OfSong) "Show options" else "Open",
                    onLongClickLabel = "Move or unpin",
                    onLongClick = { showMenu = true },
                    onClick = onOpen
                )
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
            if (onMoveLeft != null) {
                StyledDropdownItem(R.drawable.chevron_left, "Move left") { choose(onMoveLeft) }
            }
            if (onMoveRight != null) {
                StyledDropdownItem(R.drawable.chevron_right, "Move right") { choose(onMoveRight) }
            }
            StyledDropdownItem(R.drawable.pin, "Unpin") { choose(onUnpin) }
        }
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
    AsyncImage(
        model = rememberCoverRequest(path),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)
    )
}
