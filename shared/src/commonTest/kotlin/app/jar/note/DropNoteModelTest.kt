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
    private fun model(j: Jar = jar) = DropNoteModel(j, store, { log += "enqueue" }, clock)

    @Test
    fun invalidDoesNotSave() = runTest {
        val m = model()
        assertFalse(m.submit())
        assertEquals(DraftProblem.Empty, m.state.value.problem)
        assertTrue(log.isEmpty())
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
}
