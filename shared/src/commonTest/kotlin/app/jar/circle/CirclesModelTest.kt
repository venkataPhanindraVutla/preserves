package app.jar.circle

import app.jar.FakeCircles
import app.jar.FakeJars
import app.jar.MapStore
import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.jar.Jar
import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.LocalTime
import kotlinx.io.IOException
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
    fun anOlderAnswerNeverReplacesANewerOne() = runTest {
        val answers = mutableListOf<CompletableDeferred<List<Circle>>>()
        val slow = object : CircleRepository by circles {
            override suspend fun mine() = CompletableDeferred<List<Circle>>().also { answers += it }.await()
        }
        val gang = Circle("c1", "Gang", "X", 7, LocalTime(18, 0))
        val cache = HomeCache(MapStore(), "u1")
        val m = CirclesModel(slow, jars, this, cache); runCurrent()
        m.refresh(); runCurrent()
        answers[1].complete(listOf(gang)); runCurrent()
        answers[0].complete(emptyList()); advanceUntilIdle()
        assertEquals(listOf(gang), m.state.value.circles)
        assertEquals(listOf(gang), cache.home()?.first)
    }

    @Test
    fun notFoundShowsNotice() = runTest {
        circles.joinResult = JoinResult.NotFound
        val m = CirclesModel(circles, jars, this)
        m.join("zzzz"); advanceUntilIdle()
        assertEquals("No group with that code", m.state.value.error?.en)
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
    fun cachedGroupsShowBeforeTheNetworkAnswers() = runTest {
        val store = MapStore()
        circles.circles = listOf(Circle("c1", "Home", "AB12CD", 7, LocalTime(18, 0)))
        CirclesModel(circles, jars, this, HomeCache(store, "u1")); advanceUntilIdle()
        val m = CirclesModel(circles, jars, this, HomeCache(store, "u1"))
        assertEquals(circles.circles, m.state.value.circles)
        advanceUntilIdle()
        assertEquals(false, m.state.value.offline)
    }

    @Test
    fun groupsSayHowManyPeopleAlsoFromTheCache() = runTest {
        val store = MapStore()
        circles.circles = listOf(Circle("c1", "Home", "AB12CD", 7, LocalTime(18, 0)))
        circles.membersOf = mapOf("c1" to listOf(Member("u1", "Asha", "🫙"), Member("u2", "Priya", "🌻")))
        val first = CirclesModel(circles, jars, this, HomeCache(store, "u1"))
        assertEquals(false, first.state.value.loaded)
        advanceUntilIdle()
        assertEquals(mapOf("c1" to 2), first.state.value.people)
        assertTrue(first.state.value.loaded)
        val again = CirclesModel(circles, jars, this, HomeCache(store, "u1"))
        assertEquals(mapOf("c1" to 2), again.state.value.people)
        assertTrue(again.state.value.loaded)
        advanceUntilIdle()
    }

    private fun group(id: String, code: String = "X") = Circle(id, id, code, 7, LocalTime(18, 0))

    @Test
    fun leavingAndDeletingReportBackOnlyOnceTheServerAgrees() = runTest {
        val done = mutableListOf<String>(); val told = mutableListOf<Msg>()
        circles.circles = listOf(group("c1"), group("c2"))
        val refusing = object : CircleRepository by circles {
            override suspend fun leave(id: String) = throw IOException("no signal")
            override suspend fun delete(id: String) = throw CircleHasNotes()
        }
        val refused = CirclesModel(refusing, jars, this); advanceUntilIdle()
        refused.leave("c1", { told += it.msg }) { done += "left" }; advanceUntilIdle()
        refused.delete("c1", { told += it.msg }) { done += "deleted" }; advanceUntilIdle()
        assertEquals(listOf(Msg.NO_SIGNAL, Msg.GROUP_HAS_NOTES), told)
        assertEquals(emptyList(), done)
        assertEquals(null, refused.state.value.leaving ?: refused.state.value.deleting)
        val m = CirclesModel(circles, jars, this); advanceUntilIdle()
        m.leave("c1") { done += "left" }; assertEquals("c1", m.state.value.leaving); advanceUntilIdle()
        m.delete("c2") { done += "deleted" }; assertEquals("c2", m.state.value.deleting); advanceUntilIdle()
        assertEquals(listOf("left", "deleted"), done)
    }

    @Test
    fun aGroupIsOnlyLeftOnceItsWaitingDeletesAreSent() = runTest {
        circles.circles = listOf(group("c1")); var waits: Notice? = Notice(Msg.NO_SIGNAL); val said = mutableListOf<Notice>(); var gone = 0
        val m = CirclesModel(circles, jars, this, beforeLeaving = { waits }); advanceUntilIdle()
        m.leave("c1", said::add) { gone++ }; advanceUntilIdle()
        m.delete("c1", said::add) { gone++ }; advanceUntilIdle()
        assertEquals(listOf(Notice(Msg.NO_SIGNAL), Notice(Msg.NO_SIGNAL)), said); assertEquals(0, gone); assertEquals(emptyList(), circles.left)
        waits = null
        m.leave("c1", said::add) { gone++ }; advanceUntilIdle()
        assertEquals(1, gone); assertEquals(listOf("c1"), circles.left)
    }

    @Test
    fun aDeleteWhoseAnswerWasLostIsDoneAndASecondIsNotSent() = runTest {
        circles.circles = listOf(group("c1"))
        var tries = 0; var gone = 0
        val repo = object : CircleRepository by circles {
            override suspend fun delete(id: String) { if (tries++ == 0) { circles.circles = emptyList(); throw IOException("answer lost") } else throw NotMaker() }
        }
        val m = CirclesModel(repo, jars, this); advanceUntilIdle()
        m.delete("c1") { gone++ }; m.delete("c1") { gone++ }; advanceUntilIdle()
        m.delete("c1") { gone++ }; advanceUntilIdle()
        assertEquals(1 to 1, tries to gone)
    }

    /** Starting groups on a server that makes the first one but loses its answer. */
    private inner class LosesAnswer : CircleRepository by circles {
        var lose = true; var starts = 0
        override suspend fun create(name: String): Circle { starts++; return circles.create(name).also { if (lose) { lose = false; throw IOException("answer lost") } } }
    }

    @Test
    fun aGroupWhoseAnswerWasLostIsNotStartedTwice() = runTest {
        circles.circles = listOf(group("Gang")) // another one, of the same name
        val repo = LosesAnswer(); var opened = 0
        val m = CirclesModel(repo, jars, this); advanceUntilIdle()
        m.create("Gang ") { opened++ }; advanceUntilIdle()
        assertEquals("No signal. Try again when you're back online.", m.state.value.error?.en)
        m.refresh(); advanceUntilIdle()
        m.create("Gang") { opened++ }; advanceUntilIdle()
        assertEquals(1, repo.starts); assertEquals(1, opened)
        assertEquals("c2", m.state.value.started)
        assertEquals(2, m.state.value.circles.size)
        m.create("Gang"); advanceUntilIdle() // a third, on purpose
        assertEquals(2, repo.starts)
    }

    @Test
    fun aGroupThatWasNotMadeIsStartedOnTheNextTry() = runTest {
        val repo = object : CircleRepository by circles {
            var fails = true
            override suspend fun create(name: String) = if (fails) throw IOException("no signal") else circles.create(name)
        }
        val m = CirclesModel(repo, jars, this); advanceUntilIdle()
        m.create("Gang"); advanceUntilIdle()
        circles.offline = IOException("no signal"); repo.fails = false
        m.create("Gang"); advanceUntilIdle()
        assertEquals(emptyList(), circles.circles) // can't tell yet whether the first one was made
        circles.offline = null
        m.create("Gang"); advanceUntilIdle()
        assertEquals(listOf("Gang"), m.state.value.circles.map { it.name })
        assertEquals("c1", m.state.value.started)
    }

    @Test
    fun aGroupLeftIsGoneFromThePhoneEvenIfTheSignalDropsAfter() = runTest {
        circles.circles = listOf(group("c1"))
        val cache = HomeCache(MapStore(), "u1").apply { saveMembers("c1", listOf(Member("u1", "Asha", ""))) }
        val repo = object : CircleRepository by circles { override suspend fun leave(id: String) { circles.offline = IOException("no signal") } }
        val m = CirclesModel(repo, jars, this, cache); advanceUntilIdle()
        m.leave("c1"); advanceUntilIdle()
        assertEquals(emptyList(), m.state.value.circles)
        assertEquals(emptyList(), cache.home()?.first)
        assertNull(cache.members("c1"))
    }

    @Test
    fun aGroupJoinedByCodeIsTheOneStarted() = runTest {
        val repo = object : CircleRepository by circles { override suspend fun join(code: String): JoinResult { circles.circles = listOf(group("c1"), group("c2", code)); return JoinResult.Joined } }
        circles.circles = listOf(group("c1"))
        val m = CirclesModel(repo, jars, this); advanceUntilIdle()
        m.join(" ab12cd "); advanceUntilIdle()
        assertEquals("c2", m.state.value.started)
    }

    @Test
    fun onlyAnAnswerFromTheServerIsFresh() = runTest {
        circles.circles = listOf(group("c1"))
        val cache = HomeCache(MapStore(), "u1")
        val m = CirclesModel(circles, jars, this, cache); assertEquals(0, m.state.value.fresh); advanceUntilIdle()
        val n = m.refresh(); advanceUntilIdle()
        assertEquals(n, m.state.value.fresh)
        circles.offline = IOException("no signal")
        m.refresh(); advanceUntilIdle()
        assertEquals(n, m.state.value.fresh)
    }

    @Test
    fun whatAnOlderVersionCachedIsStillRead() {
        val store = MapStore().apply { put("home.cache", """{"owner":"u1","circles":[],"jars":{"c1":[]},"members":{"c1":[{"id":"u1","display_name":"Asha","avatar":""}]}}""") }
        assertEquals(listOf("Asha"), HomeCache(store, "u1").members("c1")?.map { it.displayName })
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
