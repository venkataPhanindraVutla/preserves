package app.jar.jar

import app.jar.FakeJars
import app.jar.account.Msg
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

class PastModelTest {
    private val jars = FakeJars()
    private val one = Opening("j1", Instant.parse("2026-12-31T14:30:00Z"), 3)

    /** No signal, or a server without the past openings yet: it says so, and trying again reads them. */
    @Test
    fun aFailedReadSaysWhyAndTryingAgainReadsThem() = runTest {
        jars.past = listOf(one); jars.offline = IOException("down")
        val m = PastModel(jars, this); m.refresh(); advanceUntilIdle()
        assertNull(m.state.value.openings); assertEquals(Msg.NO_SIGNAL, m.state.value.error?.msg)
        jars.offline = null; m.refresh(); advanceUntilIdle()
        assertEquals(PastState(listOf(one)), m.state.value)
    }

    @Test
    fun whatWasReadStaysWhenTheSignalDrops() = runTest {
        jars.past = listOf(one)
        val m = PastModel(jars, this); m.refresh(); advanceUntilIdle()
        jars.offline = IOException("down"); m.refresh(); advanceUntilIdle()
        assertEquals(listOf(one), m.state.value.openings); assertNotNull(m.state.value.error)
    }
}
