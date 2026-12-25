package dev.pschmitt.jellyfin.utils

import dev.pschmitt.jellyfin.core.presentation.dummy.dummyMovie
import dev.pschmitt.jellyfin.models.JollyfinMovie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchTimeTest {
    private fun film(name: String, runtimeSeconds: Long, positionSeconds: Long = 0): JollyfinMovie =
        dummyMovie.copy(
            name = name,
            runtimeTicks = runtimeSeconds * 10_000_000,
            playbackPositionTicks = positionSeconds * 10_000_000,
        )

    @Test
    fun minutesLeftIsRoundedUp() {
        assertEquals(15, film("a", runtimeSeconds = 14 * 60 + 48).minutesLeft)
        assertEquals(15, film("a", runtimeSeconds = 15 * 60).minutesLeft)
        assertEquals(9, film("a", runtimeSeconds = 15 * 60, positionSeconds = 6 * 60).minutesLeft)
    }

    @Test
    fun unknownRuntimeHasNoMinutesLeft() {
        assertNull(film("a", runtimeSeconds = 0).minutesLeft)
        assertFalse(film("a", runtimeSeconds = 0, positionSeconds = 60).isStarted)
    }

    @Test
    fun finishedItemsCountFromTheBeginningAgain() {
        val finished = film("a", runtimeSeconds = 600, positionSeconds = 600)
        assertFalse(finished.isStarted)
        assertEquals(10, finished.minutesLeft)
        assertEquals(0f, finished.watchedFraction)
    }

    @Test
    fun limitCountsWhatIsLeftAndPutsStartedOnesFirst() {
        val items =
            listOf(
                film("fits", runtimeSeconds = 10 * 60),
                film("too long", runtimeSeconds = 90 * 60),
                film("almost done", runtimeSeconds = 90 * 60, positionSeconds = 80 * 60),
                film("unknown", runtimeSeconds = 0),
            )
        assertEquals(listOf("almost done", "fits"), items.fittingInto(30).map { it.name })
    }

    @Test
    fun withoutALimitNothingIsDropped() {
        val items = listOf(film("a", 600), film("unknown", 0), film("b", 600, positionSeconds = 60))
        assertEquals(listOf("b", "a", "unknown"), items.fittingInto(null).map { it.name })
        assertTrue(emptyList<JollyfinMovie>().fittingInto(null).isEmpty())
    }
}
