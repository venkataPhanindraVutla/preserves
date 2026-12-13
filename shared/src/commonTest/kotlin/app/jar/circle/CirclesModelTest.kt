package app.jar.circle

import app.jar.FakeCircles
import app.jar.FakeJars
import app.jar.account.Msg
import app.jar.jar.JarJoinResult
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CirclesModelTest {
    private val circles = FakeCircles()
    private val jars = FakeJars()

    @Test
    fun codeIsTrimmedAndUppercased() = runTest {
        val m = CirclesModel(circles, jars, this)
        m.join("  ab12cd "); advanceUntilIdle()
        assertEquals(listOf("AB12CD"), circles.joined)
        assertNull(m.state.value.error)
        assertEquals(false, m.state.value.joining)
    }

    @Test
    fun notFoundShowsNotice() = runTest {
        circles.joinResult = JoinResult.NotFound
        val m = CirclesModel(circles, jars, this)
        m.join("zzzz"); advanceUntilIdle()
        assertEquals("No circle with that code", m.state.value.error?.en)
    }

    @Test
    fun fullDuoShowsNotice() = runTest {
        jars.joinResult = JarJoinResult.Full
        val m = CirclesModel(circles, jars, this)
        m.joinDuo("abc123"); advanceUntilIdle()
        assertEquals(listOf("ABC123"), jars.joined)
        assertEquals("This jar already has two people", m.state.value.error?.en)
    }

    @Test
    fun tooManyTriesShowsNotice() = runTest {
        circles.joinResult = JoinResult.TooManyTries
        jars.joinResult = JarJoinResult.TooManyTries
        val m = CirclesModel(circles, jars, this)
        m.join("a"); advanceUntilIdle()
        assertEquals("Too many tries. Try again in an hour.", m.state.value.error?.en)
        m.joinDuo("a"); advanceUntilIdle()
        assertEquals("Too many tries. Try again in an hour.", m.state.value.error?.en)
    }
}
