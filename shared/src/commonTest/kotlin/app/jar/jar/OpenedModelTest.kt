package app.jar.jar

import app.jar.FakeNotes
import app.jar.note.OpenedNote
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.time.Instant

private val at = Instant.parse("2026-12-31T14:30:00Z")

private fun note(i: Int, author: String = "a", name: String? = "Priya") =
    OpenedNote("n$i", author, Instant.fromEpochSeconds(1000L + i), body = "note $i", authorName = name)

@OptIn(ExperimentalCoroutinesApi::class)
class OpenedModelTest {
    private fun TestScope.model(notes: FakeNotes) = OpenedModel("j1", at, notes, backgroundScope)
    private fun OpenedModel.ready() = assertIs<OpenedState.Ready>(state.value)

    @Test
    fun loadsInTheOrderGivenAndStartsAtTheFirstNote() = runTest {
        val notes = FakeNotes().apply { opened = (1..5).map { note(it) } }
        val m = model(notes)
        assertEquals(OpenedState.Loading, m.state.value)
        runCurrent()
        assertEquals(listOf("n1", "n2", "n3", "n4", "n5"), m.ready().notes.map { it.id })
        assertEquals(0, m.ready().index)
    }

    @Test
    fun shuffleKeepsEveryNoteOnceAndStartsAgainAtTheFirst() = runTest {
        val notes = FakeNotes().apply { opened = (1..20).map { note(it) } }
        val m = model(notes)
        runCurrent()
        m.openAt(7)
        m.shuffle(42)
        val r = m.ready()
        assertEquals((1..20).map { "n$it" }.sorted(), r.notes.map { it.id }.sorted())
        assertEquals(0, r.index)
        assertEquals(true, r.shuffled)
        assertNotEquals((1..20).map { "n$it" }, r.notes.map { it.id })
        m.shuffle(42)
        assertEquals(r.notes, m.ready().notes)
        m.shuffle(7)
        assertNotEquals(r.notes, m.ready().notes)
    }

    @Test
    fun startGoesBackToTimeOrder() = runTest {
        val notes = FakeNotes().apply { opened = (1..6).map { note(it) } }
        val m = model(notes)
        runCurrent()
        m.shuffle(1); m.next()
        m.start()
        assertEquals(listOf("n1", "n2", "n3", "n4", "n5", "n6"), m.ready().notes.map { it.id })
        assertEquals(0, m.ready().index)
        assertEquals(false, m.ready().shuffled)
    }

    @Test
    fun nextAndPreviousStopAtTheEnds() = runTest {
        val notes = FakeNotes().apply { opened = (1..3).map { note(it) } }
        val m = model(notes)
        runCurrent()
        m.previous()
        assertEquals(0, m.ready().index)
        repeat(5) { m.next() }
        assertEquals(2, m.ready().index)
        m.previous()
        assertEquals(1, m.ready().index)
        m.openAt(0); assertEquals(0, m.ready().index)
        m.openAt(9); assertEquals(0, m.ready().index)
        m.openAt(-1); assertEquals(0, m.ready().index)
        m.openAt(2); assertEquals(2, m.ready().index)
    }

    @Test
    fun failureThenRetry() = runTest {
        val notes = FakeNotes().apply { opened = listOf(note(1)); openedFails = IllegalStateException("offline") }
        val m = model(notes)
        runCurrent()
        assertEquals(OpenedState.Error, m.state.value)
        notes.openedFails = null
        m.retry()
        assertEquals(OpenedState.Loading, m.state.value)
        runCurrent()
        assertEquals(1, m.ready().notes.size)
    }

    @Test
    fun anEmptyResultIsTheLoadErrorSoRetryIsOffered() = runTest {
        val notes = FakeNotes()
        val m = model(notes)
        runCurrent()
        assertEquals(OpenedState.Error, m.state.value)
        notes.opened = listOf(note(1))
        m.retry(); runCurrent()
        assertEquals(1, m.ready().notes.size)
    }

    @Test
    fun aNoteIDeletedThatTheServerStillHasIsNotShown() = runTest {
        val notes = FakeNotes().apply { opened = listOf(note(1), note(2)) }
        val m = OpenedModel("j1", at, notes, backgroundScope) { setOf(note(1).id) }; runCurrent()
        assertEquals(listOf(note(2)), m.ready().notes)
    }

    @Test
    fun anOldLoadCannotOverwriteARetry() = runTest {
        val notes = FakeNotes().apply { opened = listOf(note(1)); openedGate = CompletableDeferred() }
        val m = model(notes)
        runCurrent()
        m.retry()
        notes.opened = listOf(note(2))
        notes.openedGate!!.complete(Unit)
        runCurrent()
        assertEquals(listOf("n2"), m.ready().notes.map { it.id })
    }

    @Test
    fun writersByCountThenNameWithMeAndStrangersTogether() {
        val notes = listOf(
            note(1, "p", "Priya"), note(2, "p", "Priya"), note(3, "p", "Priya"), note(4, "p", "Priya"),
            note(5, "s", "Sam"), note(6, "s", "Sam"), note(7, "s", "Sam"),
            note(8, "me", "Asha"), note(9, "me", "Asha"), note(10, "me", "Asha"),
            note(11, "x", null), note(12, "y", null),
            note(13, "m", "Mo"), note(14, "m", "Mo"), note(15, "b", "Ben"), note(16, "b", "Ben"),
        )
        val w = writers(notes, "me")
        assertEquals(listOf("Priya" to 4, "Asha" to 3, "Sam" to 3, "Ben" to 2, "Mo" to 2, null to 2), w.map { it.name to it.count })
        assertEquals(listOf(false, true, false, false, false, false), w.map { it.isMe })
        assertEquals(null, w.last().authorId)
    }

    @Test
    fun dotsAreCappedAroundTheCurrentNote() {
        assertEquals(0..2, dotWindow(3, 1))
        assertEquals(0..6, dotWindow(60, 0))
        assertEquals(0..6, dotWindow(60, 3))
        assertEquals(27..33, dotWindow(60, 30))
        assertEquals(53..59, dotWindow(60, 59))
        assertEquals(0..6, dotWindow(7, 6))
        assertEquals(IntRange.EMPTY, dotWindow(0, 0))
    }
}
