package com.tejasnair.apollo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tejasnair.apollo.ui.screens.LabelFront
import com.tejasnair.apollo.ui.theme.artworkSeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

// Opening the player out of a cover on a page. The player gets ready out of sight, then a copy of the cover
// flies up into it, in the same way as the one on a song sheet.

/** How much of a cover has to be on the screen for the player to open from it. */
private const val ENOUGH_SEEN = 0.4f

/** The longest to wait for the player to be ready. */
private const val READY_MILLIS = 250

/** Whether enough of a cover is on the screen. [seen] is the part of [whole] that is. */
internal fun isEnoughSeen(seen: Rect, whole: Rect): Boolean =
    whole.width > 0f && whole.height > 0f &&
            seen.width.coerceAtLeast(0f) * seen.height.coerceAtLeast(0f) >= whole.width * whole.height * ENOUGH_SEEN

/** A cover on a page that the player can open from. */
@Stable
internal class PageCover {
    private var coordinates: LayoutCoordinates? = null

    /** The picture it shows, if it is only one. */
    var path: String? = null
        private set
    var corner: Dp = 0.dp
        private set
    var art: @Composable (Modifier) -> Unit = {}
        private set

    fun update(path: String?, corner: Dp, art: @Composable (Modifier) -> Unit) {
        this.path = path
        this.corner = corner
        this.art = art
    }

    /** Where it is, or null if it has been scrolled away. */
    fun place(): Rect? {
        val cover = coordinates?.takeIf { it.isAttached } ?: return null
        return cover.placeInRoot().takeIf { isEnoughSeen(cover.boundsInRoot(), it) }
    }

    /** Goes on the cover itself. It hides it while the copy is away, and lets it back if the player is closed part way. */
    @Composable
    fun modifier(): Modifier {
        DisposableEffect(this) { onDispose { coordinates = null } }
        val player = LocalPlayerSheet.current
        return Modifier
            .onGloballyPositioned { coordinates = it }
            .graphicsLayer {
                val lifted = player?.lifted
                if (lifted != null && lifted.cover === this@PageCover && lifted.hasLeft) alpha = 1f - player.openingAmount
            }
    }
}

/** [art] draws the same picture as the page does, for the copy. [path] is for when that is a single picture. */
@Composable
internal fun rememberPageCover(path: String?, corner: Dp, art: @Composable (Modifier) -> Unit): PageCover {
    val cover = remember { PageCover() }
    SideEffect { cover.update(path, corner, art) }
    return cover
}

/** A page's [cover] on its way into the player, where it ends up as [picture]. */
@Stable
internal class LiftedCover(val cover: PageCover, val picture: String?) {
    /** Until then the page still shows its own. */
    var hasLeft by mutableStateOf(false)
}

/** Opens the player from a page. */
@Stable
internal class PlayerLauncher(
    private val player: PlayerSheetState?,
    private val scope: CoroutineScope,
    private val density: Density
) {
    var onOpenPlayer: () -> Unit = {}
    private var isStarting = false

    /**
     * Calls [play] and opens the player out of [cover], or up from the bottom of the screen if that can't be
     * seen. [picture] is the cover that the player will show, on the label of a record if [isVinyl].
     */
    fun open(cover: PageCover?, picture: String?, isVinyl: Boolean = false, play: () -> Unit) {
        if (player == null) {
            play()
            onOpenPlayer()
            return
        }
        if (isStarting || player.opening != null) return
        isStarting = true
        scope.launch {
            try {
                // The player has the right colours from the start
                val seed = artworkSeed(picture)
                val place = cover?.place()
                val lifted = if (cover == null || place == null) null else LiftedCover(cover, picture)
                try {
                    player.openFrom(
                        cover = if (lifted == null || place == null) SheetCover(Rect.Zero, corner = 0f, rises = true)
                        else SheetCover(place, corner = with(density) { cover?.corner?.toPx() ?: 0f }, isLabel = isVinyl),
                        next = NextSong(songId = null, cover = picture, seed = seed),
                        lifted = lifted
                    )
                    play()
                    // Anything that still holds up a frame would be taken out of the animation
                    withTimeoutOrNull(READY_MILLIS.milliseconds) { snapshotFlow { player.openingArt }.first { it != null } }
                    repeat(2) { withFrameNanos { } }
                    lifted?.hasLeft = true
                } finally {
                    onOpenPlayer()
                }
            } finally {
                isStarting = false
            }
        }
    }
}

@Composable
internal fun rememberPlayerLauncher(onOpenPlayer: () -> Unit): PlayerLauncher {
    val player = LocalPlayerSheet.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val launcher = remember(player, scope, density) { PlayerLauncher(player, scope, density) }
    SideEffect { launcher.onOpenPlayer = onOpenPlayer }
    return launcher
}

/** Moves and shapes a copy of a cover to be at [art], less [origin]. */
internal fun GraphicsLayerScope.putAt(art: ArtPlace, origin: Offset = Offset.Zero) {
    val scale = art.bounds.width / size.width
    alpha = art.alpha
    transformOrigin = TransformOrigin(0f, 0f)
    translationX = art.bounds.left - origin.x
    translationY = art.bounds.top - origin.y
    scaleX = scale
    scaleY = scale
    shape = RoundedCornerShape(art.corner / scale)
    shadowElevation = art.elevation
    clip = true
}

/**
 * The copy of a page's cover. It fades into the song's own on the way if that is different, and turns to match
 * a record as it lands on it.
 */
@Composable
internal fun LiftedCoverCopy(state: PlayerSheetState, lifted: LiftedCover, from: SheetCover, origin: Offset, spin: () -> Float) {
    val turn = remember { CoverTurn() }
    val density = LocalDensity.current

    Box(
        modifier = Modifier
            .clearAndSetSemantics { }
            .graphicsLayer {
                val place = state.openingArt?.invoke()
                if (lifted.hasLeft && place != null) putAt(place, origin) else alpha = 0f
            }
            .size(with(density) { from.bounds.width.toDp() }, with(density) { from.bounds.height.toDp() })
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (from.isLabel) rotationZ = turn.follow(spin(), state.isCoverHome) * state.bloom.coerceIn(0f, 1f)
                }
        ) {
            lifted.cover.art(Modifier.fillMaxSize())
            if (!from.isLabel && lifted.picture != lifted.cover.path) CoverImage(
                path = lifted.picture,
                loadSize = COVER_PX,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = pageFade(state.expansion) }
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        }
        if (from.isLabel) LabelFront(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = detailsFade(state.expansion) }
        )
    }
}
