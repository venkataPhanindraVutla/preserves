package app.jar.remind

import app.jar.account.KeyValueStore

/** Circles whose weekly reminder the user turned off, kept as a comma-separated list in the key-value store. */
class MutedCircles(private val store: KeyValueStore) {
    fun ids(): Set<String> = store.get(KEY)?.split(',')?.filter { it.isNotEmpty() }?.toSet().orEmpty()

    fun set(circleId: String, muted: Boolean) {
        val next = if (muted) ids() + circleId else ids() - circleId
        if (next.isEmpty()) store.remove(KEY) else store.put(KEY, next.joinToString(","))
    }

    private companion object { const val KEY = "muted_circles" }
}
