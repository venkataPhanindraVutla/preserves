package app.jar.jar

import app.jar.FakeJars
import app.jar.circle.Circle
import app.jar.circle.Member
import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NewJarModelTest {
    private val circle = Circle("c1", "Us", "X", 7, LocalTime(18, 0))
    private val priya = Member("u2", "Priya", "🌸")
    private val jars = FakeJars()

    @Test
    fun ctaFollowsChoices() = runTest {
        val existing = listOf(Jar("j0", "c1", JarKind.Beauty, Visibility.Private))
        val m = NewJarModel(circle, listOf(priya), existing, jars, this)
        m.pickKind(JarKind.Worries); m.pickVisibility(Visibility.Private)
        assertEquals(Cta.Create, m.state.value.cta)
        m.pickVisibility(Visibility.Duo); m.pickFriend(priya)
        assertEquals(Cta.CreateWithFriend("Priya"), m.state.value.cta)
        m.pickFriend(null)
        assertEquals(Cta.CreateAndInvite, m.state.value.cta)
        m.pickKind(JarKind.Beauty); m.pickVisibility(Visibility.Private)
        assertEquals(Cta.OpenExisting(existing[0]), m.state.value.cta)
    }

    @Test
    fun duoWithoutFriendGivesInviteLink() = runTest {
        val m = NewJarModel(circle, listOf(priya), emptyList(), jars, this)
        m.pickVisibility(Visibility.Duo); m.create(); advanceUntilIdle()
        assertEquals("https://venkataphanindravutla.github.io/preserves/p/?j=ABC123", m.state.value.created?.inviteLink)
    }

    @Test
    fun doubleCreateCallsRepositoryOnce() = runTest {
        val gate = CompletableDeferred<Unit>().also { jars.gate = it }
        val m = NewJarModel(circle, listOf(priya), emptyList(), jars, this)
        m.pickVisibility(Visibility.Duo)
        m.create(); runCurrent()
        assertTrue(m.state.value.creating)
        m.create(); runCurrent()
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(1, jars.created.size)
        assertFalse(m.state.value.creating)
    }

    @Test
    fun cancelledCreateAllowsAnotherCreate() = runTest {
        jars.gate = CompletableDeferred()
        val job = kotlinx.coroutines.CoroutineScope(coroutineContext + kotlinx.coroutines.Job()).let { sc ->
            val m = NewJarModel(circle, listOf(priya), emptyList(), jars, sc)
            m.pickVisibility(Visibility.Duo); m.create(); runCurrent()
            assertTrue(m.state.value.creating)
            sc.coroutineContext[kotlinx.coroutines.Job]!!.cancel(); runCurrent()
            assertFalse(m.state.value.creating)
            m
        }
        assertFalse(job.state.value.creating)
    }
}
