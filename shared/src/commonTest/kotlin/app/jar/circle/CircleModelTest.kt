package app.jar.circle

import app.jar.FakeCircles
import app.jar.FakeJars
import app.jar.MapStore
import app.jar.jar.Jar
import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.io.IOException
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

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

    @Test
    fun showsLastSeenJarsAndMembersOffline() = runTest {
        val store = MapStore()
        val jars = FakeJars().apply { circleJars = listOf(Jar("j1", "c1", JarKind.Beauty, Visibility.Circle)) }
        repo.memberList = listOf(Member("u1", "Asha", "🫙"))
        CircleModel(circle, repo, jars, this, HomeCache(store, "u1")); advanceUntilIdle()

        repo.offline = IOException("no signal"); jars.offline = IOException("no signal")
        val m = CircleModel(circle, repo, jars, this, HomeCache(store, "u1")); advanceUntilIdle()
        assertEquals(jars.circleJars, m.state.value.jars)
        assertEquals(repo.memberList, m.state.value.members)
        assertTrue(m.state.value.offline)
        assertNull(m.state.value.error)
        assertEquals(jars.circleJars.single(), HomeCache(store, "u1").jar("j1"))
    }
}
