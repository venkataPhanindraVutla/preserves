package app.jar.home

import app.jar.FakeJars
import app.jar.MapStore
import app.jar.circle.HomeCache
import app.jar.jar.HomeJar
import app.jar.jar.JarRepository
import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class HomeModelTest {
    private val jars = FakeJars()
    private val store = MapStore()
    private fun jar(id: String, dropped: Boolean, day: Long = 1, kind: JarKind = JarKind.Beauty) = HomeJar(
        id, null, null, kind, Visibility.Private, memberCount = 1, droppedCount = if (dropped) 1 else 0,
        myDropped = dropped, nextOpening = Instant.fromEpochSeconds(day * 86400),
    )

    @Test
    fun ordersWaitingJarsFirst() = runTest {
        jars.homeJars = listOf(
            jar("done", true, 1), jar("late", false, 5), jar("songs", false, 2, JarKind.Songs),
            jar("worries", false, 2, JarKind.Worries),
        )
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        assertEquals(listOf("worries", "songs", "late", "done"), m.state.value.jars.map { it.id })
    }

    @Test
    fun waitingJarsComeFirst() = runTest {
        jars.homeJars = listOf(jar("a", true), jar("b", false))
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        assertEquals("b", m.state.value.jars[0].id)
    }

    @Test
    fun offlineFallsBackToCache() = runTest {
        jars.homeJars = listOf(jar("a", false))
        HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        jars.offline = IOException("no signal")
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        assertEquals(listOf("a"), m.state.value.jars.map { it.id })
        assertTrue(m.state.value.offline)
        assertNull(m.state.value.error)
        val none = HomeModel(jars, HomeCache(store, "u2"), this); advanceUntilIdle()
        assertNotNull(none.state.value.error)
    }

    @Test
    fun aJarIForgetGoesAtOnceAndFromThePhone() = runTest {
        jars.homeJars = listOf(jar("a", false), jar("b", false))
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        jars.offline = IOException("no signal")
        m.forget { it.id == "a" }
        assertEquals(listOf("b"), m.state.value.jars.map { it.id })
        advanceUntilIdle()
        assertEquals(listOf("b"), m.state.value.jars.map { it.id })
        assertEquals(listOf("b"), HomeCache(store, "u1").homeJars()?.map { it.id })
    }

    @Test
    fun onlyTheServersAnswerIsFresh() = runTest {
        jars.homeJars = listOf(jar("a", false))
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        jars.offline = IOException("no signal")
        val n = m.refresh(); advanceUntilIdle()
        assertTrue(m.state.value.fresh < n)
        jars.offline = null
        val again = m.refresh(); advanceUntilIdle()
        assertEquals(again, m.state.value.fresh)
    }

    @Test
    fun cachedJarsShowBeforeASlowNetworkAnswers() = runTest {
        jars.homeJars = listOf(jar("old", false))
        HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        val gate = CompletableDeferred<Unit>(); jars.mineGate = gate
        jars.homeJars = listOf(jar("old", false), jar("new", false))
        val m = HomeModel(jars, HomeCache(store, "u1"), this)
        assertEquals(listOf("old"), m.state.value.jars.map { it.id }) // at once: nothing has run yet
        runCurrent()
        assertFalse(m.state.value.loading)
        assertFalse(m.state.value.offline)
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(2, m.state.value.jars.size)
    }

    @Test
    fun onlyAFirstLoadWithNothingCachedIsLoading() = runTest {
        val gate = CompletableDeferred<Unit>(); jars.mineGate = gate
        val m = HomeModel(jars, HomeCache(store, "u1"), this); runCurrent()
        assertTrue(m.state.value.loading)
        gate.complete(Unit); advanceUntilIdle()
        assertFalse(m.state.value.loading)
        // No jars is an answer too: looking again later must not bring the placeholders back.
        jars.mineGate = CompletableDeferred()
        m.refresh(); runCurrent()
        assertFalse(m.state.value.loading)
        assertFalse(HomeModel(jars, HomeCache(store, "u1"), backgroundScope).state.value.loading)
        jars.mineGate!!.complete(Unit)
    }

    @Test
    fun offlineWithNothingCachedSaysSoAndCanTryAgain() = runTest {
        jars.offline = IOException("no signal")
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        assertFalse(m.state.value.loading)
        assertEquals("No signal. Try again when you're back online.", m.state.value.error?.en)
        jars.offline = null; jars.homeJars = listOf(jar("a", false))
        m.refresh()
        assertTrue(m.state.value.loading)
        assertNull(m.state.value.error)
        advanceUntilIdle()
        assertEquals(listOf("a"), m.state.value.jars.map { it.id })
        assertFalse(m.state.value.loading)
    }

    @Test
    fun anErrorGoesWhenASecondRequestInFlightAnswers() = runTest {
        val first = CompletableDeferred<Unit>(); val second = CompletableDeferred<Unit>()
        jars.mineGate = first
        val m = HomeModel(jars, HomeCache(store, "u1"), this); runCurrent()
        jars.mineGate = second
        m.refresh(); runCurrent()
        jars.offline = IOException("no signal"); first.complete(Unit); runCurrent()
        assertNotNull(m.state.value.error)
        jars.offline = null; jars.homeJars = listOf(jar("a", false)); second.complete(Unit); advanceUntilIdle()
        assertNull(m.state.value.error)
        assertEquals(1, m.state.value.jars.size)
    }

    /** Every question to the server in the order asked, each answered when and as the test says. */
    private class Asked : JarRepository by FakeJars() {
        val answers = mutableListOf<CompletableDeferred<List<HomeJar>>>()
        override suspend fun mine() = CompletableDeferred<List<HomeJar>>().also { answers += it }.await()
    }

    @Test
    fun theLookThreeSecondsAfterTheOpeningNeverReplacesTheOneAtTwenty() = runTest {
        val asked = Asked()
        val m = HomeModel(asked, HomeCache(store, "u1"), this); runCurrent()
        val sealed = jar("a", true)
        asked.answers[0].complete(listOf(sealed)); runCurrent()
        m.refresh(); m.refresh(); runCurrent()
        val opened = sealed.copy(openedAt = sealed.nextOpening, openedCount = 4)
        asked.answers[2].complete(listOf(opened)); runCurrent()
        asked.answers[1].complete(listOf(sealed)); advanceUntilIdle()
        assertEquals(listOf(opened), m.state.value.jars)
        assertEquals(listOf(opened), HomeCache(store, "u1").homeJars())
    }

    @Test
    fun anOlderFailureSaysNothingOnceANewerAnswerIsShown() = runTest {
        val asked = Asked()
        val m = HomeModel(asked, HomeCache(store, "u1"), this); runCurrent()
        m.refresh(); runCurrent()
        asked.answers[1].complete(listOf(jar("a", true))); runCurrent()
        asked.answers[0].completeExceptionally(IOException("no signal")); advanceUntilIdle()
        assertFalse(m.state.value.offline)
        assertNull(m.state.value.error)
    }

    @Test
    fun anOlderAnswerStillCountsWhenTheNewerOneFailed() = runTest {
        val asked = Asked()
        val m = HomeModel(asked, HomeCache(store, "u1"), this); runCurrent()
        m.refresh(); runCurrent()
        asked.answers[1].completeExceptionally(IOException("no signal")); runCurrent()
        asked.answers[0].complete(listOf(jar("a", true))); advanceUntilIdle()
        assertEquals(listOf("a"), m.state.value.jars.map { it.id })
        assertNull(m.state.value.error)
    }

    @Test
    fun aJarStartedBeforeTheListIsKnownJoinsTheAnswerOnItsWay() = runTest {
        val asked = Asked(); val cache = HomeCache(store, "u1")
        val m = HomeModel(asked, cache, this); runCurrent()
        m.add(jar("new", false)); runCurrent()
        assertEquals(listOf("new"), m.state.value.jars.map { it.id })
        assertTrue(m.state.value.loading)
        assertNull(cache.homeJars()) // one jar is not the whole list
        asked.answers[0].complete(listOf(jar("old", false))); runCurrent()
        assertEquals(listOf("new", "old"), m.state.value.jars.map { it.id })
        assertEquals(setOf("new", "old"), cache.homeJars()?.map { it.id }?.toSet())
        // Asked after it was made, this one knows: the jar is gone again.
        asked.answers[1].complete(listOf(jar("old", false))); advanceUntilIdle()
        assertEquals(listOf("old"), m.state.value.jars.map { it.id })
    }

    @Test
    fun aJarStartedBeforeTheListIsKnownStaysWithNoSignal() = runTest {
        jars.offline = IOException("no signal")
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        m.add(jar("new", false)); advanceUntilIdle()
        assertEquals(listOf("new"), m.state.value.jars.map { it.id })
        assertNotNull(m.state.value.error)
        m.forget { it.id == "new" }; jars.offline = null; advanceUntilIdle()
        assertEquals(emptyList(), m.state.value.jars)
    }

    @Test
    fun aJoinedJarIsAwaitedBesideTheOnesAlreadyThere() = runTest {
        val asked = Asked()
        val m = HomeModel(asked, HomeCache(store, "u1"), this); runCurrent()
        asked.answers[0].complete(listOf(jar("a", false))); runCurrent()
        m.refresh(); assertFalse(m.state.value.loading) // only looking again
        m.awaitJars(); runCurrent()
        assertTrue(m.state.value.loading)
        asked.answers[1].complete(listOf(jar("a", false))); runCurrent() // asked before the join
        assertTrue(m.state.value.loading)
        assertEquals(listOf("a"), m.state.value.jars.map { it.id })
        asked.answers[2].complete(listOf(jar("a", false), jar("b", false))); advanceUntilIdle()
        assertFalse(m.state.value.loading)
        m.awaitJars(); runCurrent()
        asked.answers[3].completeExceptionally(IOException("no signal")); advanceUntilIdle()
        assertFalse(m.state.value.loading)
        assertTrue(m.state.value.offline)
        assertEquals(2, m.state.value.jars.size)
    }

    @Test
    fun jarsOfOneKindAreInNameThenIdOrder() = runTest {
        jars.homeJars = listOf(jar("3", true), jar("2", true).copy(name = "songs"), jar("1", true).copy(name = "Songs"), jar("0", true).copy(name = "Goa"), jar("9", true))
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        assertEquals(listOf("3", "9", "0", "1", "2"), m.state.value.jars.map { it.id })
    }

    @Test
    fun eachJarIsInOneSectionInAFixedOrder() {
        val now = Instant.fromEpochSeconds(1_800_000_000)
        val duo = jar("duo", false).copy(visibility = Visibility.Duo, code = "ABC123", memberCount = 1)
        val list = listOf(
            duo, duo.copy(id = "duoDone", myDropped = true), jar("done", true), jar("wait", false),
            duo.copy(id = "joined", memberCount = 2, partnerName = "Priya"),
            jar("open", true).copy(openedAt = now - 1.days, openedCount = 2),
            duo.copy(id = "openDuo", openedAt = now - 1.days, openedCount = 1),
            jar("openedLongAgo", true).copy(openedAt = now - 8.days, openedCount = 2),
        )
        assertEquals(
            listOf(
                HomeSection.OpenNow to listOf("open", "openDuo"), HomeSection.Waiting to listOf("wait", "joined"),
                HomeSection.Added to listOf("done", "openedLongAgo"), HomeSection.NobodyJoined to listOf("duo", "duoDone"),
            ),
            homeSections(list, now).map { (s, js) -> s to js.map { it.id } },
        )
        assertEquals(listOf(HomeSection.Added), homeSections(listOf(jar("done", true)), now).map { it.first })
    }

    @Test
    fun emptyWhenNoJars() = runTest {
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        assertEquals(emptyList(), m.state.value.jars)
        assertEquals(false, m.state.value.loading)
    }

    @Test
    fun theJarScreenOpensTheFreshHomeListNotAStaleCopy() = runTest {
        val cache = HomeCache(store, "u1")
        cache.saveHome(emptyList(), listOf(app.jar.jar.Jar("a", null, JarKind.Beauty, Visibility.Duo, name = "Old")))
        jars.homeJars = listOf(jar("a", false).copy(name = "New", visibility = Visibility.Duo, memberCount = 2, leaveDeletes = true))
        HomeModel(jars, cache, this); advanceUntilIdle()
        val open = cache.jar("a")!!
        assertEquals("New", open.name)
        assertEquals(2, open.memberCount)
        assertTrue(open.leaveDeletes)
    }

    @Test
    fun leaveDeletesDecodesFromMyJars() {
        val row = """{"id":"a","kind_key":"beauty","visibility":"duo","member_count":1,"dropped_count":0,"my_dropped":false,
            "next_opening":"2027-06-30T14:30:00Z","leave_deletes":true}"""
        assertTrue(kotlinx.serialization.json.Json.decodeFromString(HomeJar.serializer(), row).leaveDeletes)
    }
}
