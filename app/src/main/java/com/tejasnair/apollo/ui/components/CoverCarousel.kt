package com.tejasnair.apollo.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.tejasnair.apollo.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sign
import kotlin.time.Duration.Companion.milliseconds

/** How far a cover has to be dragged to change song, as a part of the way to the next one. */
private const val SWIPE_AT = 0.3f

/** A quicker swipe than this changes song however short it is, in covers a second. */
private const val FLICK_SPEED = 1.2f

/** How much of a drag the cover follows when there is no song that way. */
private const val RESISTANCE = 0.22f

/** The fastest a swipe can send the covers, in covers a second. Any quicker and they would go past their place. */
private const val MAX_SPEED = 8f

/** How long a swiped cover waits for its song to start before it goes back. */
private const val SONG_WAIT_MILLIS = 400

/** Which way the covers go from one queue entry to another: 1 for the next one, -1 for the previous, or 0 to just swap. */
internal fun slideDirection(queue: List<String>, from: String, to: String, loops: Boolean): Int {
    val start = queue.indexOf(from)
    val end = queue.indexOf(to)
    return when {
        start < 0 || end < 0 -> 0 // A new queue
        loops && start == queue.lastIndex && end == 0 && start != end -> 1 // Round to the first song
        else -> (end - start).sign
    }
}

/**
 * Which way a swipe goes when it is let go: 1 for the next song, -1 for the previous one, or 0 to stay.
 * [offset] is how far the cover is from its place and [dragged] how far this swipe has moved it, both in
 * covers, and [speed] is in covers a second. They are apart as a cover can be caught while it is still moving.
 */
internal fun swipeStep(offset: Float, dragged: Float, speed: Float, hasPrevious: Boolean, hasNext: Boolean): Int {
    val step = when {
        abs(speed) > FLICK_SPEED -> if (speed.sign == dragged.sign) speed.sign.toInt() else 0
        abs(offset) > SWIPE_AT -> offset.sign.toInt()
        else -> 0
    }
    return if (step > 0 && !hasNext || step < 0 && !hasPrevious) 0 else step
}

/**
 * Where a cover dragged by [offset] goes. It stops at the next one, or at [reach] if it was caught further
 * away than that, and holds back if there is no song that way.
 */
internal fun draggedPlace(offset: Float, reach: Float, hasPrevious: Boolean, hasNext: Boolean): Float {
    val hasSong = if (offset > 0f) hasNext else hasPrevious
    val limit = maxOf(reach, 1f)
    return if (hasSong) offset.coerceIn(-limit, limit) else offset * RESISTANCE
}

/** A song's place in the queue, as the same song can be there more than once. */
internal data class CarouselSong(val key: String, val song: Song)

/**
 * The covers in the player, side by side. Each song that plays takes the next place along the strip, and
 * [scroll] follows it there, so any number of quick changes are one movement that speeds up to catch the last.
 */
@Stable
internal class CoverCarousel(private val scope: CoroutineScope, first: CarouselSong?) {
    /** Where the current song is on the strip. */
    var position by mutableIntStateOf(0)
        private set

    /** The part of the strip in the middle of the player. */
    var scroll by mutableFloatStateOf(0f)
        private set

    var current by mutableStateOf(first)
        private set
    private var previous by mutableStateOf<Song?>(null)
    private var next by mutableStateOf<Song?>(null)

    /** Songs still on their way out. */
    private val passed = mutableStateMapOf<Int, Song>()

    private var speed = 0f
    private var moving: Job? = null
    private var heading = 0
    private var isDragging = false
    private var dragStart = 0f
    private var dragged = 0f

    /** The places that can be seen at the moment. */
    val shown: IntRange by derivedStateOf { floor(scroll).toInt()..ceil(scroll).toInt() }

    fun songAt(place: Int): Song? = passed[place] ?: when (place) {
        position -> current?.song
        position - 1 -> previous
        position + 1 -> next
        else -> null
    }

    /** Which way the next change of song goes, for when the queue can't tell. */
    fun head(direction: Int) {
        heading = direction
    }

    /** Takes the song that is playing and those either side of it. They all change at once, so nothing flashes. */
    fun update(playing: CarouselSong, previous: Song?, next: Song?, direction: Int) {
        val old = current
        if (old != null && old.key != playing.key) {
            val step = if (direction == 0 || heading == 0) direction else heading
            heading = 0
            if (step == 0) {
                stop()
                passed.clear()
                scroll = position.toFloat()
                dragStart = 0f
                dragged = 0f
            } else {
                passed[position] = old.song
                position += step
                passed.remove(position)
                // A song can end under a finger, which keeps hold of the strip where it is
                if (isDragging) dragStart -= step else slide()
            }
        }
        if (old?.key == playing.key) heading = 0 // It went round to the same song
        current = playing
        this.previous = previous
        this.next = next
    }

    private fun stop() {
        moving?.cancel()
        moving = null
    }

    private suspend fun slideTo(place: Int) {
        animate(
            initialValue = scroll,
            targetValue = place.toFloat(),
            initialVelocity = speed,
            animationSpec = spring(dampingRatio = 0.92f, stiffness = 210f, visibilityThreshold = 0.0005f)
        ) { value, velocity ->
            scroll = value
            speed = velocity
        }
        speed = 0f
    }

    /** Carries on at the speed it is already going. */
    private fun slide() {
        stop()
        moving = scope.launch {
            slideTo(position)
            passed.clear()
        }
    }

    /** For when the song starts again instead of changing: the cover starts to leave, then thinks better of it. */
    fun nudge() {
        stop()
        moving = scope.launch {
            animate(scroll, position - 0.07f, animationSpec = tween(110)) { value, _ -> scroll = value }
            speed = 0f
            slideTo(position)
            passed.clear()
        }
    }

    fun startDrag() {
        stop()
        speed = 0f
        isDragging = true
        dragStart = scroll - position
        dragged = 0f
    }

    /** Moves with a finger by [amount], in covers. */
    fun drag(amount: Float) {
        dragged -= amount
        val offset = dragStart + dragged
        scroll = position + draggedPlace(offset, abs(dragStart), songAt(position - 1) != null, songAt(position + 1) != null)
    }

    /** Lets go at [fingerSpeed], in covers a second. [onSwipe] changes the song, if it was far or quick enough. */
    fun endDrag(fingerSpeed: Float, onSwipe: (direction: Int) -> Unit) {
        isDragging = false
        val hasPrevious = previous != null
        val hasNext = next != null
        val step = swipeStep(scroll - position, dragged, -fingerSpeed, hasPrevious, hasNext)
        val isHeldBack = if (dragged > 0f) !hasNext else !hasPrevious
        speed = if (isHeldBack) 0f else (-fingerSpeed).coerceIn(-MAX_SPEED, MAX_SPEED)
        if (step == 0) return slide()

        // Sets off straight away. The song has usually changed by the next frame, which takes over from this
        val place = position + step
        moving = scope.launch {
            slideTo(place)
            if (songAt(place)?.songId != songAt(position)?.songId) {
                delay(SONG_WAIT_MILLIS.milliseconds)
                slideTo(position)
            }
            // A queue of one song goes round to itself, so this is the same cover
            scroll = position.toFloat()
            passed.clear()
        }
        head(step)
        onSwipe(step)
    }
}

@Composable
internal fun rememberCoverCarousel(first: CarouselSong?): CoverCarousel {
    val scope = rememberCoroutineScope()
    return remember { CoverCarousel(scope, first) }
}
