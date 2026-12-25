package dev.pschmitt.jellyfin.utils

import dev.pschmitt.jellyfin.models.JollyfinItem

private const val TICKS_PER_MINUTE = 600_000_000L

/** Whole minutes of a position or runtime, rounded down. */
fun ticksToMinutes(ticks: Long): Int = (ticks / TICKS_PER_MINUTE).toInt()

/** Whether playback of this item was started and not finished. */
val JollyfinItem.isStarted: Boolean
    get() = playbackPositionTicks > 0 && playbackPositionTicks < runtimeTicks

/**
 * Minutes it takes to watch the rest of this item (all of it if it wasn't started), rounded up so
 * it never promises too little. Null if the runtime isn't known.
 */
val JollyfinItem.minutesLeft: Int?
    get() {
        if (runtimeTicks <= 0) return null
        val left = if (isStarted) runtimeTicks - playbackPositionTicks else runtimeTicks
        return ((left + TICKS_PER_MINUTE - 1) / TICKS_PER_MINUTE).toInt()
    }

/** How far playback got, from 0 to 1. */
val JollyfinItem.watchedFraction: Float
    get() = if (isStarted) playbackPositionTicks.toFloat() / runtimeTicks else 0f

/**
 * The items that fit into [maxMinutes] (all of them if null), started ones first and otherwise in
 * the given order. An item with an unknown runtime never fits a limit.
 */
fun <T : JollyfinItem> List<T>.fittingInto(maxMinutes: Int?): List<T> =
    filter { item -> maxMinutes == null || item.minutesLeft?.let { it <= maxMinutes } == true }
        .sortedByDescending { it.isStarted }
