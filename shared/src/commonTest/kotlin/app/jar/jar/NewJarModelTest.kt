package app.jar.jar

import app.jar.FakeCircles
import app.jar.FakeJars
import app.jar.MapStore
import app.jar.circle.Circle
import app.jar.circle.HomeCache
import app.jar.circle.Member
import app.jar.note.JarKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NewJarModelTest {
    private val gang = Circle("c1", "Sunday Gang", "X", 7, LocalTime(18, 0))
    private val college = Circle("c2", "College", "Y", 7, LocalTime(18, 0))
    private val me = Member("u1", "Venkat", "🫙")
    private val priya = Member("u2", "Priya", "🌸")
    private val rohan = Member("u3", "Rohan", "🦊")
    private val jars = FakeJars()
    private val people = FakeCircles().apply { membersOf = mapOf("c1" to listOf(me, priya), "c2" to listOf(me, priya, rohan)) }
    private val cache = HomeCache(MapStore(), "u1")

    private fun model(scope: CoroutineScope, groups: List<Circle> = listOf(gang, college), start: Circle? = null) =
        NewJarModel(start, groups, "u1", jars, people, cache, scope)

    @Test
    fun everyGroupIsListedWithItsPeopleAndNobodyIsPicked() = runTest {
        val m = model(this); advanceUntilIdle()
        assertEquals(listOf("c1", "c2"), m.state.value.groups.map { it.id })
        assertEquals(listOf(2, 3), m.state.value.groups.map { m.state.value.members[it.id]?.size })
        assertNull(m.state.value.with)
    }

    @Test
    fun withNobodyPickedNothingIsMade() = runTest {
        val m = model(this); m.setName("Diary"); m.create(); advanceUntilIdle()
        assertFalse(m.state.value.canStart)
        assertEquals(emptyList(), jars.created)
    }

    @Test
    fun theGroupItWasOpenedFromIsPickedEvenBeforeTheListKnowsIt() = runTest {
        assertEquals(With.Group("c2"), model(backgroundScope, start = college).state.value.with)
        val m = model(backgroundScope, groups = emptyList(), start = college)
        assertEquals(With.Group("c2"), m.state.value.with)
        assertEquals(listOf("c2"), m.state.value.groups.map { it.id })
    }

    @Test
    fun aGroupThatLoadsLaterIsOnlyListedButTheOneJustStartedIsPicked() = runTest {
        val m = model(this, groups = emptyList())
        m.setGroups(listOf(gang)); advanceUntilIdle()
        assertEquals(listOf(gang), m.state.value.groups)
        assertEquals(2, m.state.value.members["c1"]?.size)
        assertNull(m.state.value.with) // never moved to a group behind the person's back
        m.setGroups(listOf(gang, college), started = "c2")
        assertEquals(With.Group("c2"), m.state.value.with)
        m.pick(With.Me); m.setGroups(listOf(gang, college, gang.copy(id = "c3")), started = "c3")
        assertEquals(With.Me, m.state.value.with)
    }

    @Test
    fun theGroupItWasOpenedFromCannotBePickedOnceItIsGone() = runTest {
        val m = model(this, start = college); m.setName("Goa"); advanceUntilIdle()
        m.setGroups(listOf(gang))
        assertEquals(listOf("c1"), m.state.value.groups.map { it.id })
        assertNull(m.state.value.with)
    }

    @Test
    fun aPickedGroupThatIsGoneLeavesNothingPicked() = runTest {
        val m = model(this); m.setName("Goa"); m.pick(With.Group("c1")); advanceUntilIdle()
        m.setGroups(listOf(college))
        assertNull(m.state.value.with)
        assertFalse(m.state.value.canStart)
    }

    @Test
    fun theNameIsNeededTrimmedSentAndAtMost40() = runTest {
        val m = model(this); m.pick(With.Group("c1"))
        m.setName("   "); m.create(); advanceUntilIdle()
        assertFalse(m.state.value.canStart)
        assertEquals(emptyList(), jars.created)
        m.setName(" Goa 2026 "); m.pickKind(JarKind.Places); m.create(); advanceUntilIdle()
        assertEquals(listOf("c1/places/circle/Goa 2026"), jars.created)
        m.setName("Goa\n2026")
        assertEquals("Goa 2026", m.state.value.name)
        m.setName("x".repeat(60))
        assertEquals(40, m.state.value.name.length)
        m.setName("x".repeat(39) + "🫙") // an emoji is two units: never half of one
        assertEquals("x".repeat(39), m.state.value.name)
    }

    @Test
    fun aPersonalJarSendsNoGroup() = runTest {
        val m = model(this, start = gang)
        m.setName("Diary"); m.pick(With.Me); m.create(); advanceUntilIdle()
        assertEquals(listOf("null/beauty/private/Diary"), jars.created)
    }

    @Test
    fun oneFriendOffersEveryGroupMateOnceWithoutMe() = runTest {
        val m = model(this); m.pick(With.Friend); advanceUntilIdle()
        assertEquals(listOf(priya, rohan), m.state.value.mates)
        m.setName("Us"); m.pickFriend(rohan); m.create(); advanceUntilIdle()
        assertEquals(listOf("duo/beauty/u3/Us"), jars.created)
    }

    @Test
    fun aFriendPickedThenAnotherChoiceIsForgotten() = runTest {
        val m = model(this); advanceUntilIdle()
        m.pick(With.Friend); m.pickFriend(priya); m.pick(With.Me); m.pick(With.Friend)
        m.setName("Us"); m.create(); advanceUntilIdle()
        assertEquals(listOf("duo/beauty/null/Us"), jars.created)
        assertEquals("https://venkataphanindravutla.github.io/preserves/p/?j=ABC123", m.state.value.created?.inviteLink)
    }

    @Test
    fun peopleComeFromTheCacheWithNoSignal() = runTest {
        cache.saveMembers("c1", listOf(me, priya))
        people.offline = IOException("no signal")
        val m = model(this)
        assertEquals(2, m.state.value.members["c1"]?.size)
        advanceUntilIdle()
        assertEquals(2, m.state.value.members["c1"]?.size)
        assertNull(m.state.value.members["c2"])
    }

    @Test
    fun doubleCreateCallsRepositoryOnce() = runTest {
        val gate = CompletableDeferred<Unit>().also { jars.gate = it }
        val m = model(this)
        m.setName("Us"); m.pick(With.Friend)
        m.create(); runCurrent()
        assertTrue(m.state.value.creating)
        m.create(); runCurrent()
        gate.complete(Unit); advanceUntilIdle()
        m.create(); advanceUntilIdle() // made already: the jar is opening
        assertEquals(1, jars.created.size)
        assertFalse(m.state.value.creating)
    }

    @Test
    fun cancelledCreateAllowsAnotherCreate() = runTest {
        jars.gate = CompletableDeferred()
        val scope = CoroutineScope(coroutineContext + Job())
        val m = model(scope)
        m.setName("Us"); m.pick(With.Friend); m.create(); runCurrent()
        assertTrue(m.state.value.creating)
        scope.coroutineContext[Job]!!.cancel(); runCurrent()
        assertFalse(m.state.value.creating)
    }

    @Test
    fun aFailedStartKeepsTheNameAndSaysWhy() = runTest {
        jars.createFails = IOException("no signal")
        val m = model(this); m.setName("Goa"); m.pick(With.Group("c1")); m.create(); advanceUntilIdle()
        assertEquals("No signal. Try again when you're back online.", m.state.value.error?.en)
        assertEquals("Goa", m.state.value.name)
        assertTrue(m.state.value.canStart)
    }

    @Test
    fun aRetrySendsTheSameIdAndAChangedFormAnother() = runTest {
        jars.createFails = IOException("the answer was lost")
        val m = model(this); m.pick(With.Friend); m.setName("Goa"); advanceUntilIdle()
        fun send() { m.create(); runCurrent() }
        send(); m.setName(" Goa "); send() // the server gets the same name
        m.setName("Goa 2026"); send(); m.pickKind(JarKind.Songs); send(); m.pickFriend(priya); send(); m.pick(With.Me); send(); m.pick(With.Group("c1")); send()
        assertEquals(jars.ids[0], jars.ids[1])
        assertEquals(6, jars.ids.drop(1).toSet().size)
        // Killed and opened again: what was filled in, and so its id, is still there.
        NewJarModel(null, emptyList(), "u1", jars, people, cache, this, m.state.value.form).create(); runCurrent()
        assertEquals(jars.ids[6], jars.ids[7])
    }

    @Test
    fun aMadeJarIsHandedOverAsHomeWouldShowIt() = runTest {
        val made = mutableListOf<HomeJar?>()
        fun start(pick: (NewJarModel) -> Unit) = NewJarModel(null, listOf(gang), "u1", jars, people, cache, this, onStarted = { made += it }, onFailed = { _, _ -> made += null }).also { m -> m.setName("Goa"); testScheduler.runCurrent(); pick(m); m.create(); testScheduler.runCurrent() }
        start { it.pick(With.Group("c1")) }; start { it.pick(With.Friend) }; start { it.pickFriend(priya) }; start { it.pick(With.Me) }
        assertEquals(listOf("Sunday Gang/2/null/false", "null/1/null/true", "null/2/Priya/false", "null/1/null/true"), made.map { j -> j!!.let { "${it.circleName}/${it.memberCount}/${it.partnerName}/${it.leaveDeletes}" } })
        assertEquals(listOf(0f), made.map { it!!.level(it.nextOpening) }.distinct()) // empty
        jars.createFails = IOException("no signal"); start { it.pick(With.Me) }
        assertNull(made.last())
    }
}
