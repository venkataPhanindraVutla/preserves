package app.jar.remind

import app.jar.account.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals

class MutedCirclesTest {
    private class MapStore : KeyValueStore {
        val m = mutableMapOf<String, String>()
        override fun get(key: String) = m[key]
        override fun put(key: String, value: String) { m[key] = value }
        override fun remove(key: String) { m.remove(key) }
    }

    @Test fun muteAndUnmute() {
        val s = MapStore()
        val muted = MutedCircles(s)
        muted.set("a", true); muted.set("b", true)
        assertEquals(setOf("a", "b"), MutedCircles(s).ids())
        muted.set("a", false)
        assertEquals(setOf("b"), muted.ids())
        muted.set("b", false)
        assertEquals(emptySet(), muted.ids())
    }
}
