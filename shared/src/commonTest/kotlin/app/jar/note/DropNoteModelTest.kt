package app.jar.note

import app.jar.FakeClock
import app.jar.FakeDrafts
import app.jar.jar.Jar
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class DropNoteModelTest {
    private val jar = Jar("j1", "c1", JarKind.Worries, Visibility.Circle)
    private val log = mutableListOf<String>()
    private val store = FakeDrafts(log)
    private val clock = FakeClock(Instant.fromEpochSeconds(1_000))
    private fun model(j: Jar = jar) = DropNoteModel(j, store, { log += "enqueue" }, clock, "u1")

    @Test
    fun invalidDoesNotSave() = runTest {
        val m = model()
        assertFalse(m.submit())
        assertEquals(DraftProblem.Empty, m.state.value.problem)
        assertTrue(log.isEmpty())
    }

    /** Picking another jar changes only where it goes. */
    @Test
    fun movingToAnotherJarKeepsWhatWasWritten() = runTest {
        val m = model()
        m.setBody("hello"); m.setLink("https://x.in"); m.attachPhoto("p.jpg"); m.setPlace("Cafe", 1.0, 2.0)
        val before = m.state.value.draft
        m.moveTo(Jar("j9", null, JarKind.Beauty, Visibility.Private, name = "Mine"))
        assertEquals(before.copy(jarId = "j9", kind = JarKind.Beauty), m.state.value.draft)
        assertFalse(m.state.value.signed)
        m.submit()
        assertEquals("j9" to "Mine", store.drafts.values.single().let { it.jarId to it.jarName })
        m.moveTo(jar) // once it is saved it has gone to its jar
        assertEquals("j9", m.state.value.draft.jarId)
    }

    @Test
    fun submitSavesThenEnqueues() = runTest {
        val m = model()
        m.setBody("hello")
        assertTrue(m.submit())
        assertEquals(listOf("save", "enqueue"), log)
        assertTrue(m.state.value.signed)
    }

    @Test
    fun writtenAtIsSubmitTimeNotOpenTime() = runTest {
        val m = model()
        m.setBody("hello")
        clock.t = Instant.fromEpochSeconds(5_000)
        m.submit()
        assertEquals(Instant.fromEpochSeconds(5_000), store.drafts.values.single().writtenAt)
    }

    @Test
    fun saveFailureShowsNoticeAndDoesNotEnqueue() = runTest {
        store.failSave = RuntimeException("disk full")
        val m = model(); m.setBody("hello")
        assertFalse(m.submit())
        assertEquals("Something went wrong. Try again.", m.state.value.error?.en)
        assertFalse(m.state.value.saving)
        assertFalse("enqueue" in log)
    }

    @Test
    fun doubleSubmitSavesOnce() = runTest {
        val gate = CompletableDeferred<Unit>().also { store.gate = it }
        val m = model(); m.setBody("hello")
        launch { m.submit() }; runCurrent()
        assertTrue(m.state.value.saving)
        assertFalse(m.submit())
        gate.complete(Unit); runCurrent()
        assertEquals(1, store.saves)
        assertEquals(listOf("save", "enqueue"), log)
    }

    @Test
    fun cancelledSubmitAllowsAnotherSubmit() = runTest {
        store.gate = CompletableDeferred()
        val m = model(); m.setBody("hello")
        val job = launch { m.submit() }; runCurrent()
        job.cancel(); runCurrent()
        assertFalse(m.state.value.saving)
        store.gate = null
        assertTrue(m.submit())
    }

    @Test
    fun backAfterSubmitKeepsDraft() = runTest {
        val m = model(); m.setBody("hello")
        assertTrue(m.submit())
        m.release(store)
        assertEquals(1, store.drafts.size)
    }

    @Test
    fun backBeforeSubmitDropsTheMedia() = runTest {
        val m = model(); m.setBody("hello")
        store.drafts[m.mediaId] = m.state.value.draft
        m.release(store)
        assertTrue(store.drafts.isEmpty())
    }

    @Test
    fun pendingDraftEditsInStore() = runTest {
        val old = NoteDraft("d1", "j1", JarKind.Worries, Instant.fromEpochSeconds(10), body = "first")
        store.drafts["d1"] = old
        val m = DropNoteModel(jar, store, { log += "enqueue" }, clock, "u1", initial = old)
        m.setBody("second")
        assertTrue(m.submit())
        val saved = store.drafts.getValue("d1")
        assertEquals("second", saved.body)
        assertEquals(Instant.fromEpochSeconds(10), saved.writtenAt)
        assertEquals(1, store.drafts.size)
        assertEquals("enqueue", log.last())
        m.release(store)
        assertEquals(1, store.drafts.size)
    }

    @Test
    fun abandonedDraftEditKeepsTheDraft() = runTest {
        val old = NoteDraft("d1", "j1", JarKind.Worries, Instant.fromEpochSeconds(10), body = "first")
        store.drafts["d1"] = old
        DropNoteModel(jar, store, {}, clock, "u1", initial = old).release(store)
        assertEquals(1, store.drafts.size)
    }

    @Test
    fun submitStampsTheAuthorAndItsJarsName() = runTest {
        val m = model(jar.copy(name = "Goa"))
        m.setBody("hello")
        assertTrue(m.submit())
        assertEquals("u1" to "Goa", store.drafts.values.single().let { it.authorId to it.jarName })
    }
}
