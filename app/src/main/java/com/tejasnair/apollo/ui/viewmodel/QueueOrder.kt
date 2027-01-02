package com.tejasnair.apollo.ui.viewmodel

import java.util.UUID
import kotlin.random.Random

/** One slot in the queue. The same song can be queued more than once, so each slot has its own ID. */
data class QueueEntry(
    val songId: String,
    val entryId: String = UUID.randomUUID().toString()
)

/** Shuffles only what comes after [currentIndex]. Played songs and the current song stay where they are. */
internal fun shuffleUpcoming(
    queue: List<QueueEntry>,
    currentIndex: Int,
    random: Random = Random.Default
): List<QueueEntry> {
    val upcomingStart = (currentIndex + 1).coerceIn(0, queue.size)
    return queue.take(upcomingStart) + queue.drop(upcomingStart).shuffled(random)
}

/**
 * Puts what comes after [currentIndex] back into [originalOrder] (a list of entry IDs).
 * Entries missing from [originalOrder] go last, in their current order.
 */
internal fun restoreUpcoming(
    queue: List<QueueEntry>,
    currentIndex: Int,
    originalOrder: List<String>
): List<QueueEntry> {
    val upcomingStart = (currentIndex + 1).coerceIn(0, queue.size)
    val originalPosition = originalOrder.withIndex().associate { (index, id) -> id to index }
    return queue.take(upcomingStart) +
            queue.drop(upcomingStart).sortedBy { originalPosition[it.entryId] ?: Int.MAX_VALUE }
}

/** The part of the queue that differs between two orders of the same songs, or null if they match. */
internal fun changedRange(queue: List<QueueEntry>, target: List<QueueEntry>): IntRange? {
    val first = queue.indices.firstOrNull { queue[it] != target[it] } ?: return null
    return first..queue.indices.last { queue[it] != target[it] }
}

/** The song that the next button goes to from [index], or null if there isn't one. [loops] is for the whole queue. */
internal fun songAfter(queue: List<QueueEntry>, index: Int, loops: Boolean): String? =
    (queue.getOrNull(index + 1) ?: queue.firstOrNull().takeIf { loops })?.songId

/** The song before [index], in the same way. */
internal fun songBefore(queue: List<QueueEntry>, index: Int, loops: Boolean): String? =
    (queue.getOrNull(index - 1) ?: queue.lastOrNull().takeIf { loops })?.songId
