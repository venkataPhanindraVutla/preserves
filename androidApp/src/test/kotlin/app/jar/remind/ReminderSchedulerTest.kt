package app.jar.remind

import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import app.jar.circle.Circle
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalTime
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderSchedulerTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val monday = Instant.parse("2027-01-04T10:00:00+05:30")
    private val wed = Circle("c1", "Home", "AAA", 3, LocalTime(18, 0))
    private val sun = Circle("c2", "Work", "BBB", 7, LocalTime(9, 0))

    @Before fun setUp() = WorkManagerTestInitHelper.initializeTestWorkManager(context)

    private fun states(name: String) = WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().map { it.state }

    @Test
    fun delayMatchesNextReminder() {
        val slot = ReminderScheduler.slots(listOf(wed), emptySet()).first { it.circleId == "c1" }
        // Wednesday 18:00 IST is two days and eight hours after Monday 10:00.
        assertEquals((2 * 24 + 8).hours, ReminderScheduler.delay(monday, slot))
        // Exactly on the time: next week, never negative or zero.
        assertEquals((7 * 24).hours, ReminderScheduler.delay(Instant.parse("2027-01-06T18:00:00+05:30"), slot))
        runBlocking { ReminderScheduler.apply(context, listOf(slot), monday) }
        assertEquals(listOf(WorkInfo.State.ENQUEUED), states("remind-circle-c1"))
    }

    @Test
    fun mutedCircleNotScheduled() {
        runBlocking { ReminderScheduler.apply(context, ReminderScheduler.slots(listOf(wed, sun), emptySet()), monday) }
        assertEquals(listOf(WorkInfo.State.ENQUEUED), states("remind-circle-c2"))
        // Muting cancels the work that was already queued; the other circle keeps its own.
        runBlocking { ReminderScheduler.apply(context, ReminderScheduler.slots(listOf(wed, sun), setOf("c2")), monday) }
        assertTrue(states("remind-circle-c2").all { it == WorkInfo.State.CANCELLED })
        assertEquals(listOf(WorkInfo.State.ENQUEUED), states("remind-circle-c1"))
        assertTrue(ReminderScheduler.slots(listOf(wed, sun), setOf("c2")).none { it.circleId == "c2" })
    }

    @Test
    fun appStartKeepsUnchangedSlot() {
        fun id(name: String) = WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().first { !it.state.isFinished }.id
        runBlocking { ReminderScheduler.apply(context, ReminderScheduler.slots(listOf(wed), emptySet()), monday) }
        val first = id("remind-circle-c1")
        // Opened again later with nothing changed: the queued run (maybe overdue) stays.
        runBlocking { ReminderScheduler.apply(context, ReminderScheduler.slots(listOf(wed), emptySet()), Instant.parse("2027-01-06T19:30:00+05:30")) }
        assertEquals(first, id("remind-circle-c1"))
        // A real change of day or time replaces it, and so does a forced circle.
        runBlocking { ReminderScheduler.apply(context, ReminderScheduler.slots(listOf(wed.copy(reminderWeekday = 4)), emptySet()), monday) }
        val second = id("remind-circle-c1")
        assertTrue(second != first)
        runBlocking { ReminderScheduler.apply(context, ReminderScheduler.slots(listOf(wed.copy(reminderWeekday = 4)), emptySet()), monday, replace = setOf("remind-circle-c1")) }
        assertTrue(id("remind-circle-c1") != second)
    }
}
