package app.jar.circle

import app.jar.FakeCircles
import app.jar.FakeJars
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CircleModelTest {
    private val circle = Circle("c1", "Home", "AAA", 7, LocalTime(18, 0))
    private val repo = FakeCircles().also { it.circles = listOf(circle) }

    @Test
    fun changingReminderSavesAndReschedules() = runTest {
        val rescheduled = mutableListOf<String>()
        val m = CircleModel(circle, repo, FakeJars(), this) { rescheduled += it }
        advanceUntilIdle()
        m.setReminder(5, LocalTime(20, 30)); advanceUntilIdle()
        assertEquals(listOf(Triple("c1", 5, LocalTime(20, 30))), repo.reminders)
        assertEquals(5 to LocalTime(20, 30), m.state.value.reminder)
        assertEquals(listOf("c1"), rescheduled)
    }

    @Test
    fun failedSaveShowsNoticeAndKeepsSchedule() = runTest {
        val rescheduled = mutableListOf<String>()
        repo.reminderFails = true
        val m = CircleModel(circle, repo, FakeJars(), this) { rescheduled += it }
        advanceUntilIdle()
        m.setReminder(5, LocalTime(20, 30)); advanceUntilIdle()
        assertNotNull(m.state.value.error)
        assertNull(m.state.value.reminder)
        assertEquals(emptyList(), rescheduled)
    }
}
