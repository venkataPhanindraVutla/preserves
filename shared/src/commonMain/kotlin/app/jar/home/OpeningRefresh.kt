package app.jar.home

import app.jar.seal.Openings
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Looks again after the opening: the phone's clock may run ahead of the server's, so the later looks catch a fast clock. */
private val LOOKS = listOf(3.seconds, 20.seconds, 60.seconds, 3.minutes, 10.minutes)

/** An opening this recent still counts as the current one, so a resume just after it gets the later looks. */
private val RECENT = 11.minutes

/** Delays are uptime and stop in deep sleep, so wait in short steps and look at the wall clock each time. */
private suspend fun Clock.waitUntil(at: Instant) {
    while (true) {
        val left = at - now()
        if (left <= Duration.ZERO) return
        delay(minOf(left, 1.minutes))
    }
}

/**
 * For each opening, from the one now (or just past) onwards: waits for it by the wall clock, then calls [refresh] at +3, +20 and +60 seconds,
 * 3 and 10 minutes after it (plus [jitter], which spreads everyone's calls), skipping looks already past and stopping early once [opened] says the list shows it.
 * Never returns; cancel it with its scope, and start it again on every resume so it does nothing in the background.
 */
suspend fun refreshAtOpenings(clock: Clock, jitter: Duration, opened: (Instant) -> Boolean, refresh: () -> Unit) {
    while (true) {
        val opening = Openings.next(clock.now() - RECENT)
        for (look in LOOKS) {
            val at = opening + jitter + look
            if (clock.now() >= at) continue
            clock.waitUntil(at)
            if (opened(opening)) break
            refresh()
        }
        // Until the opening no longer counts as current, so the next pass picks the next one and never spins.
        clock.waitUntil(opening + RECENT)
    }
}
