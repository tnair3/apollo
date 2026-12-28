package com.tejasnair.apollo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.model.AppTheme
import com.tejasnair.apollo.ui.theme.LocalAppearance
import com.tejasnair.apollo.ui.theme.SongTheme
import com.tejasnair.apollo.ui.theme.glowAndDots
import com.tejasnair.apollo.ui.theme.rememberArtworkSeed
import com.tejasnair.apollo.ui.viewmodel.ContinueListening
import com.tejasnair.apollo.ui.viewmodel.PlaybackViewModel

/**
 * The last thing that was played, with a button to carry on. It follows the player while something is
 * playing, and takes its colours from the cover it shows.
 */
@Composable
fun ContinueCard(
    item: ContinueListening,
    playbackViewModel: PlaybackViewModel,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    // A side that has finished stays in the player, but there is only the next one to continue
    val currentSongId = playbackViewModel.currentSongId.takeUnless { playbackViewModel.hasFinished }
    val isLoaded = currentSongId != null
    val index = if (isLoaded) {
        currentIndex(item, currentSongId, playbackViewModel.currentQueueIndex)
    } else item.index

    SongTheme(seed = rememberArtworkSeed(item.coverAt(index))) {
        CardContent(item, index, isLoaded, playbackViewModel, onOpenPlayer, modifier)
    }
}

/** [index] is the song to show. [isLoaded] is whether it is in the player, rather than waiting to be continued. */
@Composable
private fun CardContent(
    item: ContinueListening,
    index: Int,
    isLoaded: Boolean,
    playbackViewModel: PlaybackViewModel,
    onOpenPlayer: () -> Unit,
    modifier: Modifier
) {
    val colours = MaterialTheme.colorScheme
    val isBlack = LocalAppearance.current.theme == AppTheme.BLACK
    val shape = RoundedCornerShape(28.dp)
    val isPlaying = isLoaded && playbackViewModel.isPlaying
    val song = item.songs[index]

    val shown by rememberUpdatedState(item)
    val shownIndex by rememberUpdatedState(index)
    val position by rememberUpdatedState { if (isLoaded) playbackViewModel.currentPosition else item.positionMs }
    val timeLeft by remember { derivedStateOf { formatLongTime(shown.timeLeft(shownIndex, position())) } }

    fun continuePlaying() = playbackViewModel.continueQueue(item.songs, item.index, item.positionMs, item.source)

    Column(
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    0f to if (isBlack) colours.background else colours.primaryContainer,
                    0.6f to if (isBlack) colours.background else colours.surface
                )
            )
            .glowAndDots(colours.primary, showGlow = false, reach = 190.dp)
            .border(1.dp, if (isBlack) colours.outlineVariant else colours.primary.copy(alpha = 0.25f), shape)
            .clickable(onClickLabel = "Open the player") {
                if (!isLoaded) continuePlaying()
                onOpenPlayer()
            }
            .padding(18.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(item, index)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPlaying) "now playing" else "continue listening",
                    style = MaterialTheme.typography.labelMedium,
                    color = colours.primary
                )
                Text(
                    text = item.name ?: song.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colours.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                )
                Text(
                    text = if (item.name == null) song.artists else item.detail ?: song.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colours.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colours.primary)
                    .clickable(role = Role.Button) {
                        if (isLoaded) playbackViewModel.togglePlayPause() else continuePlaying()
                    }
            ) {
                Icon(
                    painter = painterResource(if (isPlaying) R.drawable.song_pause else R.drawable.song_play),
                    contentDescription = if (isPlaying) "Pause" else "Continue ${item.name ?: song.title}",
                    tint = colours.onPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                WavyProgress(
                    progress = { shown.progress(shownIndex, position()) },
                    isPlaying = isPlaying,
                    colour = colours.primary,
                    trackColour = colours.primary.copy(alpha = 0.25f),
                    height = 16.dp,
                    thickness = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Text(
                        text = item.sideName ?: "track ${index + 1} of ${item.songs.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colours.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "$timeLeft left",
                        style = MaterialTheme.typography.labelMedium,
                        color = colours.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }
        }
    }
}

/** Where the player is in [item]. Its queue can have been changed since [item] was saved. */
internal fun currentIndex(item: ContinueListening, songId: String?, queueIndex: Int): Int = when {
    item.songs.getOrNull(queueIndex)?.songId == songId -> queueIndex
    else -> item.songs.indexOfFirst { it.songId == songId }.takeIf { it >= 0 } ?: item.index
}

@Composable
private fun Cover(item: ContinueListening, index: Int) {
    val modifier = Modifier
        .size(104.dp)
        .clip(RoundedCornerShape(20.dp))
    if (item.playlist != null) return PlaylistCover(item.playlist, modifier)

    val cover = item.coverAt(index)
    Box(contentAlignment = Alignment.Center, modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (cover == null) {
            Icon(
                painter = painterResource(if (item.sideName != null) R.drawable.vinyl_placeholder else R.drawable.album),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
            )
        } else {
            AsyncImage(
                model = rememberCoverRequest(cover),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
