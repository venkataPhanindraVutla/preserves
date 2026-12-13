package app.jar.circle

import app.jar.FakeCircles
import app.jar.FakeJars
import app.jar.MapStore
import app.jar.jar.Jar
import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.datetime.LocalTime
import kotlinx.io.IOException
import app.jar.account.Msg
import app.jar.jar.JarJoinResult
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CirclesModelTest {
    private val circles = FakeCircles()
    private val jars = FakeJars()

    @Test
    fun codeIsTrimmedAndUppercased() = runTest {
        val m = CirclesModel(circles, jars, this)
        m.join("  ab 12cd "); advanceUntilIdle()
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

    @Test
    fun showsLastSeenCirclesOffline() = runTest {
        val store = MapStore()
        circles.circles = listOf(Circle("c1", "Home", "AB12CD", 7, LocalTime(18, 0)))
        jars.duoJars = listOf(Jar("d1", null, JarKind.Letters, Visibility.Duo, "XY34ZW"))
        CirclesModel(circles, jars, this, HomeCache(store, "u1")); advanceUntilIdle()

        circles.offline = IOException("no signal"); jars.offline = IOException("no signal")
        val m = CirclesModel(circles, jars, this, HomeCache(store, "u1")); advanceUntilIdle()
        assertEquals(circles.circles, m.state.value.circles)
        assertEquals(jars.duoJars, m.state.value.duos)
        assertTrue(m.state.value.offline)
        assertNull(m.state.value.error)
    }

    @Test
    fun anotherUsersCacheIsNotShown() = runTest {
        val store = MapStore()
        circles.circles = listOf(Circle("c1", "Home", "AB12CD", 7, LocalTime(18, 0)))
        CirclesModel(circles, jars, this, HomeCache(store, "u1")); advanceUntilIdle()
        circles.offline = IOException("no signal")
        val m = CirclesModel(circles, jars, this, HomeCache(store, "u2")); advanceUntilIdle()
        assertEquals(emptyList(), m.state.value.circles)
    }
}
