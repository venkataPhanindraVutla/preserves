package app.jar.remind

import app.jar.circle.Member
import app.jar.jar.Jar
import app.jar.jar.JarJoinResult
import app.jar.jar.JarRepository
import app.jar.jar.JarSummary
import app.jar.jar.Streak
import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

private class Jars(val filled: Set<String>) : JarRepository {
    val asked = mutableListOf<String>()
    val circleJars = listOf(Jar("a", "c1", JarKind.Beauty, Visibility.Circle), Jar("b", "c1", JarKind.Songs, Visibility.Private))
    val duoJars = listOf(Jar("d", null, JarKind.Letters, Visibility.Duo, "CODE"))
    override suspend fun jars(circleId: String) = circleJars.also { asked += "jars/$circleId" }
    override suspend fun jar(id: String) = error("unused")
    override suspend fun duos() = duoJars.also { asked += "duos" }
    override suspend fun create(circleId: String, kind: JarKind, visibility: Visibility) = error("unused")
    override suspend fun createDuo(kind: JarKind, friendId: String?) = error("unused")
    override suspend fun join(code: String) = JarJoinResult.Joined
    override suspend fun members(jarId: String) = emptyList<Member>()
    override suspend fun summary(jarId: String) = JarSummary(0, 0, 0, jarId in filled, Instant.parse("2027-06-30T20:00:00+05:30"))
    override suspend fun streaks(jarId: String) = emptyList<Streak>()
}

class ReminderWorkerTest {
    @Test
    fun skipsJarsAlreadyFilledThisWeek() = runBlocking {
        val left = unfilledJars(Jars(filled = setOf("a")), "c1")
        assertEquals(listOf("b"), left.map { it.id })
    }

    @Test
    fun duoJarsUseTheDuoSchedule() = runBlocking {
        val repo = Jars(filled = emptySet())
        assertEquals(listOf("d"), unfilledJars(repo, null).map { it.id })
        assertEquals(listOf("duos"), repo.asked)
        // No circle settings: Sunday 19:00 IST, from a Monday 10:00 that is six days and nine hours away.
        val duo = ReminderScheduler.slots(emptyList(), emptySet()).single()
        assertEquals(ReminderScheduler.DUOS, duo.name)
        assertEquals((6 * 24 + 9).hours, ReminderScheduler.delay(Instant.parse("2027-01-04T10:00:00+05:30"), duo))
    }
}
