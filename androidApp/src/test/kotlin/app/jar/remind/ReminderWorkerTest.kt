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
    private fun home(id: String, circle: String?, kind: JarKind, v: Visibility) = app.jar.jar.HomeJar(
        id, circle, null, kind, v, memberCount = 2, droppedCount = 0, myDropped = id in filled, nextOpening = Instant.parse("2027-06-30T20:00:00+05:30"),
    )
    // The same list Home shows: waiting means no note from me in the last 7 days.
    override suspend fun mine() = listOf(
        home("a", "c1", JarKind.Beauty, Visibility.Circle), home("b", "c1", JarKind.Songs, Visibility.Private),
        home("d", null, JarKind.Letters, Visibility.Duo), home("x", "c2", JarKind.Worries, Visibility.Circle),
    ).also { asked += "mine" }
    override suspend fun leave(jarId: String) {}
    override suspend fun rename(jarId: String, name: String?) {}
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
        assertEquals(listOf("mine"), repo.asked)
        // No circle settings: Sunday 19:00 IST, from a Monday 10:00 that is six days and nine hours away.
        val duo = ReminderScheduler.slots(emptyList(), emptySet()).single()
        assertEquals(ReminderScheduler.DUOS, duo.name)
        assertEquals((6 * 24 + 9).hours, ReminderScheduler.delay(Instant.parse("2027-01-04T10:00:00+05:30"), duo))
    }

    private val slot = Slot("remind-circle-c1", "c1", 3, kotlinx.datetime.LocalTime(18, 0))
    private val open = Instant.parse("2027-01-06T19:00:00+05:30")

    private fun run(now: Instant = open, muted: Set<String> = emptySet(), signedIn: Boolean = true, repo: JarRepository = Jars(emptySet())): Pair<List<String>, Int> {
        val posted = mutableListOf<String>()
        var generic = 0
        runBlocking { remindOnce(slot, now, muted, { signedIn }, repo, { posted += it.id }, { generic++ }) }
        return posted to generic
    }

    @Test fun signedOutPostsNothing() = assertEquals(emptyList<String>() to 0, run(signedIn = false))
    @Test fun mutedCircleWorkerPostsNothing() = assertEquals(emptyList<String>() to 0, run(muted = setOf("c1")))
    @Test fun nothingBeforeTheStart() = assertEquals(emptyList<String>() to 0, run(now = Instant.parse("2026-12-10T19:00:00+05:30")))
    @Test fun checkBuildStartRemindsEarly() {
        val early = Instant.parse("2026-12-10T19:00:00+05:30")
        try {
            app.jar.seal.Openings.useStart(early - 1.hours)
            assertEquals(listOf("a", "b") to 0, run(now = early))
        } finally { app.jar.seal.Openings.useStart(null) }
    }
    @Test fun offlineGivesOneGenericNotice() {
        val down = object : JarRepository by Jars(emptySet()) { override suspend fun mine(): List<app.jar.jar.HomeJar> = error("offline") }
        assertEquals(emptyList<String>() to 1, run(repo = down))
    }
    @Test fun postsUnfilledJars() = assertEquals(listOf("a", "b") to 0, run())
}
