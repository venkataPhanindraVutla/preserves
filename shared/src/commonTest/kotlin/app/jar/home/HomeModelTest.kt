package app.jar.home

import app.jar.FakeJars
import app.jar.MapStore
import app.jar.circle.HomeCache
import app.jar.jar.HomeJar
import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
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
    fun firstPageIsFirstWaiting() = runTest {
        jars.homeJars = listOf(jar("a", true), jar("b", false))
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        assertEquals(0, m.state.value.firstPage)
        assertEquals("b", m.state.value.jars[0].id)
        jars.homeJars = listOf(jar("a", true), jar("c", true, 2))
        m.refresh(); advanceUntilIdle()
        assertEquals(0, m.state.value.firstPage)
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
    fun emptyWhenNoJars() = runTest {
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        assertEquals(emptyList(), m.state.value.jars)
        assertEquals(0, m.state.value.firstPage)
        assertEquals(false, m.state.value.loading)
    }

    @Test
    fun leaveRemovesFromState() = runTest {
        jars.homeJars = listOf(jar("a", false), jar("b", false, 2))
        val m = HomeModel(jars, HomeCache(store, "u1"), this); advanceUntilIdle()
        m.leave("a"); advanceUntilIdle()
        assertEquals(listOf("a"), jars.leftJars)
        assertEquals(listOf("b"), m.state.value.jars.map { it.id })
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
