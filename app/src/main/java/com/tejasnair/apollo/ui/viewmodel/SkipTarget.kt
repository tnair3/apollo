package com.tejasnair.apollo.ui.viewmodel

/** How close to its end a song can be skipped, so skipping along doesn't change the song. */
private const val END_GAP_MILLIS = 2_000L

/** Where skipping by [changeMs] ends up. It stops at the start, and just before the end. */
internal fun skipTarget(positionMs: Long, changeMs: Long, durationMs: Long): Long {
    val target = positionMs + changeMs
    // An unknown length is a very low number, which would wrap round to a high one
    val end = durationMs.coerceAtLeast(0L) - END_GAP_MILLIS
    // A song that is already nearer its end than that stays where it is
    return if (changeMs < 0) target.coerceAtLeast(0L) else target.coerceAtMost(maxOf(positionMs, end))
}
