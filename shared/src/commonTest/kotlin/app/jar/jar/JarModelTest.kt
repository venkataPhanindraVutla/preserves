package app.jar.jar

import app.jar.FakeClock
import app.jar.FakeDrafts
import app.jar.FakeJars
import app.jar.FakeNotes
import app.jar.seal.Openings
import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

class JarModelTest {
    private val jar = Jar("j1", "c1", JarKind.Beauty, Visibility.Private)

    private fun TestScopeModel(clock: FakeClock, scope: kotlinx.coroutines.CoroutineScope) =
        JarModel(jar, FakeJars(), FakeNotes(), FakeDrafts(), "u1", clock, scope)

    @Test
    fun countsDownToStartBeforeJan1() = runTest {
        val clock = FakeClock(Openings.start - 10.hours)
        val m = TestScopeModel(clock, backgroundScope); runCurrent()
        assertTrue(m.state.value.notStarted)
        assertEquals(10.hours, m.state.value.countdown)
        clock.t += 1.seconds; advanceTimeBy(1_000); runCurrent()
        assertEquals(10.hours - 1.seconds, m.state.value.countdown)
    }

    @Test
    fun countsDownToNextOpeningAfterStart() = runTest {
        val now = Openings.start + 1.hours
        val m = TestScopeModel(FakeClock(now), backgroundScope); runCurrent()
        assertFalse(m.state.value.notStarted)
        assertEquals(Openings.next(now) - now, m.state.value.countdown)
    }

    @Test
    fun checkBuildStartOpensTheDrop() = runTest {
        val now = kotlin.time.Instant.parse("2026-12-15T10:00:00Z")
        try {
            Openings.useStart(now - 1.hours)
            val m = TestScopeModel(FakeClock(now), backgroundScope); runCurrent()
            assertFalse(m.state.value.notStarted)
        } finally { Openings.useStart(null) }
    }

    @Test
    fun exposesThisJarsPendingDrafts() = runTest {
        val drafts = FakeDrafts()
        val mine = app.jar.note.NoteDraft("d1", "j1", JarKind.Beauty, Openings.start, body = "x", authorId = "u1")
        drafts.drafts["d1"] = mine
        drafts.drafts["d2"] = mine.copy(id = "d2", jarId = "other")
        val m = JarModel(jar, FakeJars(), FakeNotes(), drafts, "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        assertEquals(listOf(mine), m.state.value.drafts)
        assertEquals(1, m.state.value.pendingDrafts)
    }

    private val note = app.jar.note.EditableNote("n1", "j1", Openings.start)

    @Test
    fun deleteHidesAtOnceAndCommitsAfterTheUndoWindow() = runTest {
        val notes = FakeNotes().apply { editable = listOf(note) }
        val m = JarModel(jar, FakeJars(), notes, FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        m.delete(note); runCurrent()
        assertEquals(emptyList(), m.state.value.editable)
        assertEquals(note, m.state.value.deleted)
        assertEquals(emptyList(), notes.deleted)
        advanceTimeBy(6_000); runCurrent()
        assertEquals(listOf("n1"), notes.deleted)
        assertEquals(null, m.state.value.deleted)
    }

    @Test
    fun undoBringsTheNoteBackAndNeverDeletesIt() = runTest {
        val notes = FakeNotes().apply { editable = listOf(note) }
        val m = JarModel(jar, FakeJars(), notes, FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        m.delete(note); runCurrent()
        m.undo(); advanceTimeBy(6_000); runCurrent()
        assertEquals(listOf(note), m.state.value.editable)
        assertEquals(emptyList(), notes.deleted)
    }

    @Test
    fun pendingDeleteCommitsWhenScreenLeaves() = runTest {
        val notes = FakeNotes().apply { editable = listOf(note) }
        val m = JarModel(jar, FakeJars(), notes, FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        m.delete(note); runCurrent()
        m.flush(); runCurrent()
        assertEquals(listOf("n1"), notes.deleted)
        advanceTimeBy(6_000); runCurrent()
        assertEquals(listOf("n1"), notes.deleted)
    }

    @Test
    fun listsOnlyMyDrafts() = runTest {
        val drafts = FakeDrafts()
        val base = app.jar.note.NoteDraft("d1", "j1", JarKind.Beauty, Openings.start, body = "x")
        drafts.drafts["d1"] = base.copy(authorId = "u1")
        drafts.drafts["d2"] = base.copy(id = "d2", authorId = "u2")
        drafts.drafts["d3"] = base.copy(id = "d3") // saved before drafts had an author: the first user to load it claims it
        val m = JarModel(jar, FakeJars(), FakeNotes(), drafts, "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        assertEquals(setOf("d1", "d3"), m.state.value.drafts.map { it.id }.toSet())
        assertEquals(2, m.state.value.pendingDrafts)
        assertEquals("u1", drafts.drafts["d3"]?.authorId)
    }
}
