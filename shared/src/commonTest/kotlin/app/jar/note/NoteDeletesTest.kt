package app.jar.note

import app.jar.FakeDrafts
import app.jar.FakeNotes
import app.jar.account.Msg
import app.jar.jar.Jar
import app.jar.seal.Openings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoteDeletesTest {
    private val jar = Jar("j1", null, JarKind.Beauty, Visibility.Private, name = "Goa")
    private fun delete(id: String, user: String = "u1") = NoteDelete(EditableNote(id, "j1", Openings.start), jar, user)
    private val store = FakeDrafts()
    private var user: String? = "u1"

    /** [answer] runs before each delete is done; throw to refuse it, wait to make it slow. */
    private inner class Server(val base: FakeNotes = FakeNotes()) : NoteRepository by base {
        var answer: suspend (String) -> Unit = {}
        override suspend fun delete(n: EditableNote) { answer(n.id); base.delete(n) }
    }
    private val server = Server()
    private val sent get() = server.base.deleted
    private val lost: suspend (String) -> Unit = { throw IOException("no signal") }
    private fun deletes() = NoteDeletes(store, server, { user })

    @Test
    fun nothingIsSentWhileItCanBeUndoneAndOnceOnlyAfter() = runTest {
        var queued = 0
        val d = NoteDeletes(store, server, { user }, { queued++ })
        d.hold("n1"); d.add(delete("n1"))
        assertNull(d.send()); assertEquals(emptyList(), sent); assertEquals(0, queued)
        d.release("n1"); assertEquals(1, queued)
        d.send(); d.send()
        assertEquals(listOf("n1"), sent)
        assertEquals(emptyList(), d.waiting())
    }

    @Test
    fun oneUndoneWhileAnotherIsOnItsWayIsNeverSent() = runTest {
        val d = deletes(); val gate = CompletableDeferred<Unit>(); server.answer = { gate.await() }
        d.add(delete("n1")); d.hold("n2"); d.add(delete("n2"))
        launch { d.send() }; runCurrent()
        d.undo("n2"); gate.complete(Unit); runCurrent()
        d.send(); deletes().send() // nor later, nor after a restart
        assertEquals(listOf("n1"), sent)
    }

    @Test
    fun withNoSignalBothWaitAndGoAfterARestart() = runTest {
        server.answer = lost
        val d = deletes(); d.add(delete("n1")); d.add(delete("n2"))
        assertEquals(Msg.NO_SIGNAL, d.send()?.msg)
        assertEquals(2, d.waiting().size)
        server.answer = {}
        assertNull(deletes().send())
        assertEquals(listOf("n1", "n2"), sent)
    }

    @Test
    fun oneTheServerTripsOverDoesNotHoldUpTheNext() = runTest {
        server.answer = { if (it == "n1") error("500") }
        val d = deletes(); d.add(delete("n1")); d.add(delete("n2"))
        assertEquals(Msg.SOMETHING_WRONG, d.send()?.msg)
        assertEquals(listOf("n2"), sent); assertEquals(listOf("n1"), d.waiting().map { it.note.id })
    }

    @Test
    fun noneIsSentAsAnotherPersonOrAsNobody() = runTest {
        val d = deletes(); d.add(delete("n1")); d.add(delete("n2")); d.add(delete("theirs", "u2"))
        // Someone else signs in while the first is on its way, and the server finds nothing of theirs to delete.
        server.answer = { if (it == "n1") { user = "u2"; throw NoteSealed() } }
        d.send(); assertEquals(emptyList(), sent)
        user = null; d.send(); assertEquals(emptyList(), sent)
        server.answer = {}; user = "u2"; d.send(); assertEquals(listOf("theirs"), sent)
        user = "u1"; assertEquals(emptyList(), d.refused()); d.send()
        assertEquals(listOf("theirs", "n1", "n2"), sent)
    }

    @Test
    fun anAnswerThatCameAsAnotherPersonIsNotTakenForDone() = runTest {
        val d = deletes(); d.add(delete("n1"))
        server.answer = { user = "u2" } // "nothing there", as far as they can see
        d.send(); user = "u1"
        assertEquals(listOf("n1"), d.waiting().map { it.note.id })
    }

    @Test
    fun theNextIsNotSentOnceSomeoneElseIsSignedIn() = runTest {
        val d = deletes(); d.add(delete("n1")); d.add(delete("n2"))
        server.answer = { if (it == "n1") { user = "u2"; error("500") } }
        d.send(); assertEquals(emptyList(), sent)
    }

    /** A note can be on the server with its draft still here, for a photo that is tried again: that must not bring it back. */
    @Test
    fun aDeletedNotesDraftGoesWithIt() = runTest {
        for (id in listOf("n1", "n2")) store.drafts[id] = NoteDraft(id, "j1", JarKind.Beauty, Openings.start, body = "x", authorId = "u1")
        val d = deletes(); d.add(delete("n1")); d.send()
        assertEquals(setOf("n2"), store.drafts.keys)
    }

    @Test
    fun oneThatIsTooLateIsNotTriedAgainAndIsToldOnce() = runTest {
        server.answer = { throw NoteSealed() }
        val d = deletes(); d.add(delete("n1"))
        assertNull(d.send()); assertEquals(1, d.refusals.value)
        assertEquals(emptyList(), d.waiting())
        val later = deletes(); server.answer = {}; later.send(); assertEquals(emptyList(), sent)
        assertEquals(listOf("Goa"), later.refused().map { it.jar.name })
        later.forget("n1"); assertEquals(emptyList(), later.refused())
    }
}
