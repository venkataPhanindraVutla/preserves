package app.jar.home

import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class OpeningRefreshTest {
    private val opening = Instant.parse("2026-12-31T14:30:00Z")
    private val nextYear = Instant.parse("2027-12-31T14:30:00Z")

    /** Wall time is the virtual time plus [skew]: a sleeping phone's clock jumps ahead of its delays. */
    private class Wall(val scope: TestScope, val start: Instant) : Clock {
        var skew = Duration.ZERO
        override fun now() = start + (scope.currentTime / 1000.0).seconds + skew
    }

    private val jitter = 2.seconds

    /** Refresh times as seconds after [opening] by the wall clock. */
    private fun TestScope.watch(wall: Wall, r: MutableList<Long>, opened: (Instant) -> Boolean = { false }): Job =
        backgroundScope.launch { refreshAtOpenings(wall, jitter, opened) { r += (wall.now() - opening).inWholeSeconds } }

    private fun TestScope.go(d: Duration) { advanceTimeBy(d); runCurrent() }

    @Test
    fun noRefreshBeforeTheOpening() = runTest {
        val r = mutableListOf<Long>()
        watch(Wall(this, opening - 10.days), r)
        go(10.days - 1.seconds)
        assertEquals(emptyList(), r)
    }

    @Test
    fun looksAtThreeTwentyAndSixtySecondsThenNothingUntilTheNextOpening() = runTest {
        val r = mutableListOf<Long>()
        watch(Wall(this, opening - 1.days), r)
        go(1.days + 15.minutes)
        assertEquals(listOf(5L, 22L, 62L, 182L, 602L), r)
        go(100.days)
        assertEquals(5, r.size)
        go(nextYear - (opening + 100.days + 15.minutes) + 6.seconds)
        assertEquals(5 + 1, r.size)
    }

    @Test
    fun aWaitStartedDaysEarlierFollowsTheWallClockAfterASleep() = runTest {
        val r = mutableListOf<Long>()
        val wall = Wall(this, opening - 5.days)
        watch(wall, r)
        go(1.minutes)
        // The phone slept: 4 days 23 h 55 min passed on the wall clock, almost none on the delays.
        wall.skew = 5.days - 5.minutes
        go(2.minutes)
        assertEquals(emptyList(), r)
        go(5.minutes)
        assertEquals(listOf(5L), r.take(1))
    }

    @Test
    fun aResumeJustBeforeTheOpeningRestartsTheWait() = runTest {
        val r = mutableListOf<Long>()
        val old = watch(Wall(this, opening - 5.days), r)
        go(1.days)
        old.cancel()
        watch(Wall(this, opening - 5.minutes - 1.days), r) // 19:55 by the wall clock
        go(5.minutes + 10.seconds)
        assertEquals(listOf(5L), r)
    }

    @Test
    fun aResumeJustAfterTheOpeningStillGetsTheLaterLooks() = runTest {
        val r = mutableListOf<Long>()
        watch(Wall(this, opening + 10.seconds), r)
        go(15.minutes)
        assertEquals(listOf(22L, 62L, 182L, 602L), r)
    }

    @Test
    fun aResumeAfterTheLooksWereDoneDoesNotLoop() = runTest {
        val r = mutableListOf<Long>()
        watch(Wall(this, opening + 12.minutes), r)
        go(30.days)
        assertEquals(emptyList(), r)
    }

    @Test
    fun aPhoneClockMoreThanAMinuteFastStillLooksAfterTheServerOpens() = runTest {
        // Fast by 90 s: the first three looks come before the server opens; the 3 and 10 minute looks still land after it.
        val r = mutableListOf<Long>()
        val wall = Wall(this, opening - 1.days)
        backgroundScope.launch { refreshAtOpenings(wall, jitter, { false }) { r += (wall.now() - opening).inWholeSeconds - 90 } }
        go(1.days + 15.minutes)
        assertEquals(5, r.size)
        assertEquals(listOf(182L - 90, 602L - 90), r.takeLast(2).map { it })
    }

    @Test
    fun noMoreRefreshesOnceTheListShowsTheOpening() = runTest {
        val r = mutableListOf<Long>()
        watch(Wall(this, opening - 1.days), r, opened = { _ -> r.isNotEmpty() })
        go(1.days + 10.minutes)
        assertEquals(1, r.size)
    }

    @Test
    fun cancelledWithItsScope() = runTest {
        val r = mutableListOf<Long>()
        val job = watch(Wall(this, opening - 1.days), r)
        go(1.seconds)
        job.cancel()
        go(2.days)
        assertEquals(emptyList(), r)
    }
}
