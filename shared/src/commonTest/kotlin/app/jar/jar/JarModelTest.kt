package app.jar.jar

import app.jar.FakeClock
import app.jar.FakeDrafts
import app.jar.FakeJars
import app.jar.FakeNotes
import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.note.DraftStore
import app.jar.note.NoteDelete
import app.jar.note.NoteDeletes
import app.jar.seal.Openings
import app.jar.note.EditableNote
import app.jar.note.JarKind
import app.jar.note.NoteRepository
import app.jar.note.NoteSealed
import app.jar.note.Visibility
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlinx.coroutines.cancel
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.time.Duration.Companion.seconds

class JarModelTest {
    private val jar = Jar("j1", "c1", JarKind.Beauty, Visibility.Private)

    private fun TestScopeModel(clock: FakeClock, scope: kotlinx.coroutines.CoroutineScope) =
        JarModel(jar, FakeJars(), FakeNotes(), FakeDrafts(), "u1", clock, scope)

    @Test
    fun tickerMovesNowBeforeJan1() = runTest {
        val clock = FakeClock(Openings.start - 10.hours)
        val m = TestScopeModel(clock, backgroundScope); runCurrent()
        assertTrue(m.state.value.notStarted)
        clock.t += 1.seconds; advanceTimeBy(1_000); runCurrent()
        assertEquals(Openings.start - 10.hours + 1.seconds, m.state.value.now)
    }

    @Test
    fun notStartedClearsAfterStart() = runTest {
        val now = Openings.start + 1.hours
        val m = TestScopeModel(FakeClock(now), backgroundScope); runCurrent()
        assertFalse(m.state.value.notStarted)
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
    fun aSlowDeleteStillCompletesWhenTheScreenScopeIsCancelledAfterTheUndoWindow() = runTest {
        val notes = FakeNotes().apply { editable = listOf(note); deleteGate = kotlinx.coroutines.CompletableDeferred() }
        val screen = kotlinx.coroutines.CoroutineScope(coroutineContext + kotlinx.coroutines.Job())
        val m = JarModel(jar, FakeJars(), notes, FakeDrafts(), "u1", FakeClock(Openings.start), screen, keep = backgroundScope); runCurrent()
        m.delete(note); runCurrent()
        advanceTimeBy(6_000); runCurrent()
        assertEquals(null, m.state.value.deleted)
        screen.cancel()
        notes.deleteGate!!.complete(Unit); runCurrent()
        assertEquals(listOf("n1"), notes.deleted)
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

    @Test
    fun aFailedFirstLoadSaysNoSignalAndTryAgainLoads() = runTest {
        val jars = FakeJars().apply { offline = kotlinx.io.IOException("no signal"); summary = summary.copy(totalNotes = 4) }
        val m = JarModel(jar, jars, FakeNotes(), FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope)
        assertEquals(null, m.state.value.loadError)
        runCurrent()
        assertEquals(Notice(Msg.NO_SIGNAL), m.state.value.loadError)
        assertEquals(null, m.state.value.summary)
        jars.offline = null
        m.retry()
        assertEquals(null, m.state.value.loadError)
        runCurrent()
        assertEquals(4, m.state.value.summary?.totalNotes)
        assertEquals(null, m.state.value.loadError)
    }

    @Test
    fun aRefreshThatFailsKeepsWhatWasLoadedAndLaterClears() = runTest {
        val jars = FakeJars()
        val m = JarModel(jar, jars, FakeNotes(), FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        jars.offline = kotlinx.io.IOException("no signal")
        m.refresh(); runCurrent()
        assertEquals(jars.summary, m.state.value.summary)
        assertEquals(Notice(Msg.NO_SIGNAL), m.state.value.loadError)
        jars.offline = null
        m.refresh(); runCurrent()
        assertEquals(null, m.state.value.loadError)
    }

    @Test
    fun aFailedLeaveWhileLoadingIsNotALoadFailure() = runTest {
        val jars = object : JarRepository by (FakeJars().apply { homeJars = listOf(listed) }) {
            override suspend fun leave(jarId: String) = error("refused")
            override suspend fun summary(jarId: String): JarSummary = kotlinx.coroutines.awaitCancellation()
        }
        val m = JarModel(jar, jars, FakeNotes(), FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        m.leave {}; runCurrent()
        assertEquals(Notice(Msg.SOMETHING_WRONG), m.state.value.error)
        assertEquals(null, m.state.value.loadError)
    }

    /** [jar] as Home's list has it while I am in it. */
    private val listed = HomeJar("j1", "c1", "Gang", JarKind.Beauty, Visibility.Circle, memberCount = 1, droppedCount = 0, myDropped = false, nextOpening = Instant.fromEpochSeconds(0))

    @Test
    fun aSecondLeaveIsNotSentAndOneWhoseAnswerWasLostIsDone() = runTest {
        val jars = object : JarRepository by FakeJars() { // my jars no longer have it
            var tries = 0
            override suspend fun leave(jarId: String) { tries++; throw kotlinx.io.IOException("answer lost") }
        }
        val m = JarModel(jar, jars, FakeNotes(), FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        var left = 0
        m.leave { left++ }
        assertTrue(m.state.value.leaving)
        m.leave { left++ }; runCurrent(); m.leave { left++ }; runCurrent()
        assertEquals(1 to 1, jars.tries to left)
    }

    @Test
    fun aLeaveWithNoSignalSaysSoAndCanBeTriedAgain() = runTest {
        val base = FakeJars().apply { offline = kotlinx.io.IOException("no signal") }
        val jars = object : JarRepository by base { override suspend fun leave(jarId: String) = throw base.offline!! }
        val told = mutableListOf<Notice>()
        val m = JarModel(jar, jars, FakeNotes(), FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope) { told += it }; runCurrent()
        m.leave { error("not left") }; runCurrent()
        assertEquals(Notice(Msg.NO_SIGNAL), m.state.value.error)
        assertEquals(listOf(Notice(Msg.NO_SIGNAL)), told)
        assertFalse(m.state.value.leaving)
    }

    @Test
    fun aNoteTheServerRefusedIsShownUntilItIsDeleted() = runTest {
        val drafts = FakeDrafts()
        val d = app.jar.note.NoteDraft("d1", "j1", JarKind.Beauty, Openings.start, body = "x", authorId = "u1", failed = app.jar.note.DropResult.Invalid)
        drafts.drafts["d1"] = d
        val m = JarModel(jar, FakeJars(), FakeNotes(), drafts, "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        assertEquals(listOf(d), m.state.value.refused)
        assertEquals(0, m.state.value.pendingDrafts)
        m.deleteRefused(d); runCurrent()
        assertEquals(emptyList(), m.state.value.refused)
        assertEquals(emptyMap(), drafts.drafts)
    }

    private fun sum(n: Int) = JarSummary(n, n, 0, false, Instant.fromEpochSeconds(0))

    /** A server whose counts wait for [gate] when it is set. */
    private class Gated(val base: FakeJars = FakeJars()) : JarRepository by base {
        var gate: CompletableDeferred<JarSummary>? = null
        override suspend fun summary(jarId: String) = gate?.await() ?: base.summary
    }

    @Test
    fun aDeleteMadeDuringARefreshIsStillSent() = runTest {
        val jars = Gated()
        val notes = FakeNotes().apply { editable = listOf(note) }
        val m = JarModel(jar, jars, notes, FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        jars.gate = CompletableDeferred(); m.refresh(); runCurrent()
        m.delete(note); runCurrent()
        jars.gate!!.complete(sum(1)); runCurrent()
        assertEquals(note, m.state.value.deleted, "Undo is still offered")
        advanceTimeBy(7_000); runCurrent()
        assertEquals(listOf("n1"), notes.deleted)
    }

    @Test
    fun aRenameMadeDuringARefreshIsKept() = runTest {
        val jars = Gated()
        val m = JarModel(jar.copy(name = "Old"), jars, FakeNotes(), FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        jars.gate = CompletableDeferred(); m.refresh(); runCurrent()
        m.rename("New"); runCurrent()
        jars.gate!!.complete(sum(1)); runCurrent()
        assertEquals("New", m.state.value.jar.name)
    }

    @Test
    fun theCountFallsAfterADelete() = runTest {
        val jars = FakeJars().apply { summary = sum(1); streaks = listOf(Streak("u1", "Asha", "", true, 1)) }
        val base = FakeNotes().apply { editable = listOf(note) }
        val notes = object : NoteRepository by base {
            override suspend fun delete(n: EditableNote) { base.delete(n); base.editable = emptyList(); jars.summary = sum(0); jars.streaks = listOf(Streak("u1", "Asha", "", false, 0)) }
        }
        val m = JarModel(jar, jars, notes, FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        m.delete(note); advanceTimeBy(6_000); runCurrent()
        assertEquals(listOf("n1"), base.deleted)
        assertEquals(0, m.state.value.summary?.totalNotes)
        assertEquals(0, m.state.value.streaks.single().notes)
    }

    @Test
    fun aNoteBeingDeletedDoesNotComeBack() = runTest {
        val notes = FakeNotes().apply { editable = listOf(note); deleteGate = CompletableDeferred() }
        val jars = Gated()
        val m = JarModel(jar, jars, notes, FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        m.delete(note); advanceTimeBy(6_000); runCurrent()
        m.refresh(); runCurrent()
        assertEquals(emptyList(), m.state.value.editable)
        // One more asked before the delete is through, answered after it, and then no signal.
        jars.gate = CompletableDeferred(); m.refresh(); runCurrent()
        val before = jars.gate!!; jars.gate = CompletableDeferred()
        notes.deleteGate!!.complete(Unit); runCurrent()
        before.complete(sum(1)); runCurrent()
        assertEquals(emptyList(), m.state.value.editable)
    }

    @Test
    fun aFailedDeleteBringsTheNoteBackAndTheMessageStays() = runTest {
        val base = FakeNotes().apply { editable = listOf(note) }
        val notes = object : NoteRepository by base { override suspend fun delete(n: EditableNote) = throw NoteSealed() }
        val m = JarModel(jar, FakeJars(), notes, FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        m.delete(note); advanceTimeBy(6_000); runCurrent()
        assertEquals(listOf(note), m.state.value.editable)
        m.refresh(); runCurrent()
        assertEquals(Notice(Msg.NOTE_SEALED), m.state.value.error)
        m.delete(note); runCurrent()
        assertEquals(null, m.state.value.error)
    }

    private class NoSignal(val base: FakeNotes) : NoteRepository by base {
        var down = true
        override suspend fun delete(n: EditableNote) { if (down) throw kotlinx.io.IOException("no signal"); base.delete(n); base.editable = base.editable - n }
    }

    @Test
    fun aDeleteThatCouldNotBeSentStaysDeletedHereAndGoesLater() = runTest {
        val notes = NoSignal(FakeNotes().apply { editable = listOf(note) }); val drafts = FakeDrafts()
        val m = JarModel(jar, FakeJars(), notes, drafts, "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        m.delete(note); runCurrent()
        assertEquals(listOf("n1"), drafts.waiting.keys.toList()) // on the phone before Undo is over
        advanceTimeBy(6_000); runCurrent()
        assertEquals(emptyList(), m.state.value.editable)
        assertNull(m.state.value.error)
        // The app is closed and opened again.
        val again = JarModel(jar, FakeJars(), notes, drafts, "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        assertEquals(emptyList(), again.state.value.editable)
        notes.down = false
        NoteDeletes(drafts, notes, { "u1" }).send(); again.refresh(); runCurrent()
        assertEquals(listOf("n1"), notes.base.deleted)
        assertEquals(emptyList(), again.state.value.editable)
    }

    @Test
    fun aDeleteDoneElsewhereWhileTheListWasOnItsWayStaysHidden() = runTest {
        val base = FakeNotes().apply { editable = listOf(note) }; val answer = CompletableDeferred<List<app.jar.note.EditableNote>>()
        val notes = object : NoteRepository by base { override suspend fun editable(jarId: String) = answer.await() }
        val deletes = NoteDeletes(FakeDrafts().apply { saveDelete(NoteDelete(note, jar, "u1")) }, notes, { "u1" })
        val m = JarModel(jar, FakeJars(), notes, FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope, deletes = deletes); runCurrent()
        deletes.send(); answer.complete(listOf(note)); runCurrent() // the worker is done; the list is from before
        assertEquals(listOf("n1"), base.deleted)
        assertEquals(emptyList(), m.state.value.editable)
    }

    @Test
    fun anUndoneDeleteLeavesNothingWaiting() = runTest {
        val notes = FakeNotes().apply { editable = listOf(note) }; val drafts = FakeDrafts()
        val deletes = NoteDeletes(drafts, notes, { "u1" })
        val m = JarModel(jar, FakeJars(), notes, drafts, "u1", FakeClock(Openings.start), backgroundScope, deletes = deletes); runCurrent()
        m.delete(note); m.undo(); runCurrent() // before it was even stored
        m.delete(note); runCurrent(); deletes.send(); m.undo(); runCurrent()
        m.delete(note); advanceTimeBy(4_900); m.undo(); runCurrent()
        assertEquals(emptyMap(), drafts.waiting)
        deletes.send(); NoteDeletes(drafts, notes, { "u1" }).send(); advanceTimeBy(6_000); runCurrent()
        assertEquals(emptyList(), notes.deleted)
        assertEquals(listOf(note), m.state.value.editable)
    }

    @Test
    fun leavingSendsItsDeletesFirstAndStaysWhenOneCannotGo() = runTest {
        val order = mutableListOf<String>(); var left = 0
        val jars = object : JarRepository by FakeJars() { override suspend fun leave(jarId: String) { order += "leave" } }
        val base = NoSignal(FakeNotes().apply { editable = listOf(note, note.copy(id = "n2")) })
        val notes = object : NoteRepository by base { override suspend fun delete(n: EditableNote) { base.delete(n); order += n.id } }
        val m = JarModel(jar, jars, notes, FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        m.delete(note); runCurrent(); m.delete(note.copy(id = "n2")); runCurrent()
        m.leave { left++ }; runCurrent()
        assertEquals(emptyList(), order); assertEquals(0, left)
        assertEquals(Notice(Msg.NO_SIGNAL), m.state.value.error); assertFalse(m.state.value.leaving)
        base.down = false; m.leave { left++ }; runCurrent()
        assertEquals(listOf("n1", "n2", "leave"), order); assertEquals(1, left)
    }

    @Test
    fun aDeleteThatCannotBeKeptOnThePhoneIsNotPromised() = runTest {
        val notes = FakeNotes().apply { editable = listOf(note) }
        val full = object : DraftStore by FakeDrafts() { override suspend fun saveDelete(d: NoteDelete) = throw kotlinx.io.IOException("disk full") }
        val m = JarModel(jar, FakeJars(), notes, full, "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        m.delete(note); runCurrent()
        assertEquals(listOf(note), m.state.value.editable)
        assertEquals(Notice(Msg.SOMETHING_WRONG), m.state.value.error)
    }

    @Test
    fun aDraftTheServerAlreadyHasIsNotWaiting() = runTest {
        val drafts = FakeDrafts(); val notes = FakeNotes().apply { editable = listOf(note) }; val jars = Gated()
        val sent = app.jar.note.NoteDraft("n1", "j1", JarKind.Beauty, Openings.start, body = "hello", authorId = "u1")
        drafts.drafts["n1"] = sent; drafts.drafts["n9"] = sent.copy(id = "n9")
        val m = JarModel(jar, jars, notes, drafts, "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        fun waiting() = m.state.value.drafts.map { it.id } to m.state.value.pendingDrafts
        assertEquals(listOf("n9") to 1, waiting()); assertEquals(listOf(note), m.state.value.editable)
        // Nor while the next answer is on its way, nor once the note is being deleted.
        jars.gate = CompletableDeferred(); m.refresh(); runCurrent(); assertEquals(listOf("n9") to 1, waiting())
        m.delete(note); jars.gate!!.complete(sum(1)); runCurrent(); assertEquals(listOf("n9") to 1, waiting())
    }

    @Test
    fun anOlderAnswerDoesNotReplaceANewerOne() = runTest {
        val jars = Gated()
        val m = JarModel(jar, jars, FakeNotes(), FakeDrafts(), "u1", FakeClock(Openings.start), backgroundScope); runCurrent()
        val old = CompletableDeferred<JarSummary>(); jars.gate = old; m.refresh(); runCurrent()
        jars.gate = CompletableDeferred(sum(2)); m.refresh(); runCurrent()
        assertEquals(2, m.state.value.summary?.totalNotes)
        old.complete(sum(1)); runCurrent()
        assertEquals(2, m.state.value.summary?.totalNotes)
    }

    @Test
    fun homeJarIsOpenedForSevenDays() {
        val at = Instant.fromEpochSeconds(1_800_000_000)
        fun jar(count: Int, openedAt: Instant?) = HomeJar(
            "j", null, null, JarKind.Beauty, Visibility.Circle, memberCount = 2, droppedCount = 0,
            myDropped = false, nextOpening = at, openedAt = openedAt, openedCount = count,
        )
        assertTrue(jar(1, at).isOpened(at + 7.days - 1.seconds))
        assertFalse(jar(1, at).isOpened(at + 7.days))
        assertFalse(jar(0, null).isOpened(at))
    }
}
