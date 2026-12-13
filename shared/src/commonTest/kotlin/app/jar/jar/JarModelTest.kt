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
        JarModel(jar, FakeJars(), FakeNotes(), FakeDrafts(), clock, scope)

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
}
