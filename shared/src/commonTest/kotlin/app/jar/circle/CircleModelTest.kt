package app.jar.circle

import app.jar.FakeCircles
import app.jar.MapStore
import app.jar.account.Msg
import app.jar.account.Notice
import kotlinx.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CircleModelTest {
    private val circle = Circle("c1", "Home", "AAA", 7, LocalTime(18, 0))
    private val repo = FakeCircles().also { it.circles = listOf(circle) }

    @Test
    fun aSavedReminderIsSavedEvenWhenTheListCannotBeReadAfter() = runTest {
        val rescheduled = mutableListOf<String>(); val failed = mutableListOf<Notice>()
        val lost = object : CircleRepository by repo { override suspend fun mine(): List<Circle> = throw IOException("no signal") }
        val m = CircleModel(circle, lost, this, onFailed = failed::add) { rescheduled += it }
        m.setReminder(5, LocalTime(20, 30)); advanceUntilIdle()
        assertEquals(5 to LocalTime(20, 30), m.state.value.reminder)
        assertEquals(listOf("c1"), rescheduled); assertEquals(emptyList(), failed)
    }

    @Test
    fun changingReminderSavesAndReschedules() = runTest {
        val rescheduled = mutableListOf<String>()
        val m = CircleModel(circle, repo, this) { rescheduled += it }
        advanceUntilIdle()
        m.setReminder(5, LocalTime(20, 30)); advanceUntilIdle()
        assertEquals(listOf(Triple("c1", 5, LocalTime(20, 30))), repo.reminders)
        assertEquals(5 to LocalTime(20, 30), m.state.value.reminder)
        assertEquals(listOf("c1"), rescheduled)
    }

    @Test
    fun failedSaveShowsNoticeAndKeepsSchedule() = runTest {
        val rescheduled = mutableListOf<String>(); val told = mutableListOf<Notice>()
        repo.reminderFails = true
        val m = CircleModel(circle, repo, this, onFailed = { told += it }) { rescheduled += it }
        advanceUntilIdle()
        m.setReminder(5, LocalTime(20, 30)); advanceUntilIdle()
        assertEquals(listOf(Notice(Msg.SOMETHING_WRONG)), told)
        assertNull(m.state.value.reminder)
        assertEquals(emptyList(), rescheduled)
    }

    @Test
    fun someoneRemovedIsGoneAtOnceAndAnOlderAnswerDoesNotBringThemBack() = runTest {
        val answers = mutableListOf<CompletableDeferred<List<Member>>>()
        val slow = object : CircleRepository by repo {
            override suspend fun members(id: String) = CompletableDeferred<List<Member>>().also { answers += it }.await()
        }
        val both = listOf(Member("u1", "Asha", ""), Member("u2", "Priya", ""))
        var removed = 0
        val m = CircleModel(circle, slow, this, onRemoved = { removed++ }); runCurrent()
        answers[0].complete(both); runCurrent()
        m.refresh(); runCurrent()
        m.remove("u2"); runCurrent()
        assertEquals(listOf("Asha"), m.state.value.members.map { it.displayName })
        assertEquals(1, removed)
        answers[1].complete(both); runCurrent()
        assertEquals(listOf("Asha"), m.state.value.members.map { it.displayName })
        answers[2].complete(both.take(1)); advanceUntilIdle()
    }

    @Test
    fun peopleSeenBeforeShowAtOnceAndStayOffline() = runTest {
        val store = MapStore()
        repo.memberList = listOf(Member("u1", "Asha", "🫙"))
        CircleModel(circle, repo, this, HomeCache(store, "u1")); advanceUntilIdle()

        repo.offline = IOException("no signal")
        val m = CircleModel(circle, repo, this, HomeCache(store, "u1"))
        assertEquals(repo.memberList, m.state.value.members)
        assertTrue(m.state.value.loaded)
        advanceUntilIdle()
        assertEquals(repo.memberList, m.state.value.members)
        assertTrue(m.state.value.offline)
        assertNull(m.state.value.error)
    }

    @Test
    fun withNothingSeenAFailureSaysNoSignalAndTryAgainLoads() = runTest {
        repo.memberList = listOf(Member("u1", "Asha", "🫙")); repo.offline = IOException("no signal")
        val m = CircleModel(circle, repo, this, HomeCache(MapStore(), "u1")); advanceUntilIdle()
        assertEquals(false, m.state.value.loaded)
        assertEquals(Notice(Msg.NO_SIGNAL), m.state.value.error)
        repo.offline = null
        m.refresh()
        assertNull(m.state.value.error)
        advanceUntilIdle()
        assertEquals(repo.memberList, m.state.value.members)
        assertTrue(m.state.value.loaded)
    }
}
