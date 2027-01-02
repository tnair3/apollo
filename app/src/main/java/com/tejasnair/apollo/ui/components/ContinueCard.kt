package com.tejasnair.apollo.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.model.AppTheme
import com.tejasnair.apollo.data.model.PlaylistSummary
import com.tejasnair.apollo.ui.theme.LocalAppearance
import com.tejasnair.apollo.ui.theme.SongTheme
import com.tejasnair.apollo.ui.theme.glowAndDots
import com.tejasnair.apollo.ui.theme.rememberArtworkSeed
import com.tejasnair.apollo.ui.viewmodel.ContinueListening
import com.tejasnair.apollo.ui.viewmodel.PlaybackViewModel
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest

/** How long the card takes to change to another song. */
private const val CHANGE_MILLIS = 450

/** The player's position comes in once a second, so the progress line takes that long to reach each one. */
private const val UPDATE_MILLIS = 1000

private val CoverCorner = 20.dp

/** A bigger change than this is a jump, instead of the song playing on. */
private const val PROGRESS_JUMP = 0.01f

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

    // Glides between updates, and faster to a new place when the song changes or is sought
    val progress = remember { Animatable(shown.progress(shownIndex, position())) }
    LaunchedEffect(Unit) {
        snapshotFlow { shown.progress(shownIndex, position()) }.collectLatest { target ->
            val isJump = abs(target - progress.value) > PROGRESS_JUMP
            progress.animateTo(
                targetValue = target,
                animationSpec = if (isJump) tween(CHANGE_MILLIS) else tween(UPDATE_MILLIS, easing = LinearEasing)
            )
        }
    }

    fun continuePlaying(fillsLater: Boolean = false) =
        playbackViewModel.continueQueue(item.songs, item.index, item.positionMs, item.source, fillsLater)

    val isVinyl = item.sideName != null
    val cardCover = CardCover(item.coverAt(index), item.playlist, isVinyl)
    // A playlist without a cover of its own shows a collage
    val path = if (item.playlist == null) cardCover.path else item.playlist.playlist.playlistArtUri
    val pageCover = rememberPageCover(path, CoverCorner) { CardArt(cardCover, it.background(colours.surfaceVariant)) }
    val launcher = rememberPlayerLauncher(onOpenPlayer)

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
                launcher.open(pageCover, picture = if (isVinyl) item.cover else song.songArtUri, isVinyl = isVinyl) {
                    if (!isLoaded) continuePlaying(fillsLater = true)
                }
            }
            .padding(18.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(cardCover, pageCover.modifier())
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPlaying) "now playing" else "continue listening",
                    style = MaterialTheme.typography.labelMedium,
                    color = colours.primary
                )
                Titles(
                    CardTitles(
                        title = item.name ?: song.title,
                        detail = if (item.name == null) song.artists else item.detail ?: song.title,
                        index = index
                    )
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
                PlayPauseIcon(
                    isPlaying = isPlaying,
                    contentDescription = if (isPlaying) "Pause" else "Continue ${item.name ?: song.title}",
                    tint = colours.onPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                WavyProgress(
                    progress = { progress.value },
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
                    Crossfade(
                        targetState = item.sideName ?: "track ${index + 1} of ${item.songs.size}",
                        animationSpec = tween(CHANGE_MILLIS),
                        label = "cardPlace",
                        modifier = Modifier.weight(1f, fill = false)
                    ) { place ->
                        Text(
                            text = place,
                            style = MaterialTheme.typography.labelMedium,
                            color = colours.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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

private data class CardTitles(val title: String, val detail: String, val index: Int)

/** Slides to the next song's title, or the other way for the one before. An album's stays put as its songs change. */
@Composable
private fun Titles(titles: CardTitles) {
    AnimatedContent(
        targetState = titles,
        contentKey = { it.title to it.detail },
        transitionSpec = {
            val side = if (targetState.index == initialState.index - 1) -1 else 1
            (fadeIn(tween(CHANGE_MILLIS)) + slideInHorizontally(tween(CHANGE_MILLIS)) { side * it / 5 }) togetherWith
                (fadeOut(tween(CHANGE_MILLIS / 2)) + slideOutHorizontally(tween(CHANGE_MILLIS)) { -side * it / 5 })
        },
        label = "cardTitles",
        modifier = Modifier.fillMaxWidth()
    ) { shown ->
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = shown.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
            )
            Text(
                text = shown.detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class CardCover(val path: String?, val playlist: PlaylistSummary?, val isVinyl: Boolean)

@Composable
private fun Cover(cover: CardCover, modifier: Modifier) {
    Crossfade(
        targetState = cover,
        animationSpec = tween(CHANGE_MILLIS),
        label = "cardCover",
        modifier = modifier
            .size(104.dp)
            .clip(RoundedCornerShape(CoverCorner))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) { shown -> CardArt(shown, Modifier.fillMaxSize()) }
}

@Composable
private fun CardArt(cover: CardCover, modifier: Modifier) {
    if (cover.playlist != null) PlaylistCover(cover.playlist, modifier)
    else CoverImage(
        path = cover.path,
        loadSize = COVER_PX,
        placeholder = if (cover.isVinyl) R.drawable.vinyl_placeholder else R.drawable.cover_missing,
        modifier = modifier
    )
}
