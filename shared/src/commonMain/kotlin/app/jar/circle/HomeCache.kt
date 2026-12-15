package app.jar.circle

import app.jar.account.KeyValueStore
import app.jar.jar.HomeJar
import app.jar.jar.Jar
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The last circles, duo jars, and each circle's jars and members seen online, so Home, a circle and a jar still open
 * with no signal. Holds one user's lists; another user's are never shown.
 */
class HomeCache(private val store: KeyValueStore, private val me: String) {
    @Serializable
    private data class Data(
        val owner: String,
        val circles: List<Circle> = emptyList(),
        val duos: List<Jar> = emptyList(),
        val jars: Map<String, List<Jar>> = emptyMap(),
        val members: Map<String, List<Member>> = emptyMap(),
        val homeJars: List<HomeJar>? = null,
    )

    private fun read(): Data? = store.get(KEY)
        ?.let { runCatching { Json.decodeFromString(Data.serializer(), it) }.getOrNull() }
        ?.takeIf { it.owner == me }

    private fun update(f: (Data) -> Data) = store.put(KEY, Json.encodeToString(Data.serializer(), f(read() ?: Data(me))))

    /** The circles and duo jars, or null if Home never loaded for this user. */
    fun home(): Pair<List<Circle>, List<Jar>>? = read()?.let { it.circles to it.duos }
    fun saveHome(circles: List<Circle>, duos: List<Jar>) = update { it.copy(circles = circles, duos = duos) }

    /** Home's jars, or null if they never loaded for this user. */
    fun homeJars(): List<HomeJar>? = read()?.homeJars
    fun saveHomeJars(jars: List<HomeJar>) = update { it.copy(homeJars = jars) }

    /** A circle's jars and members, or null if that circle never loaded. */
    fun circle(id: String): Pair<List<Jar>, List<Member>>? = read()?.let { d -> d.jars[id]?.let { it to d.members[id].orEmpty() } }
    fun saveCircle(id: String, jars: List<Jar>, members: List<Member>) =
        update { it.copy(jars = it.jars + (id to jars), members = it.members + (id to members)) }

    /** Home's list first: it is the freshest (renames, seats). */
    fun jar(id: String): Jar? = read()?.let { d ->
        d.homeJars?.firstOrNull { it.id == id }?.toJar() ?: (d.duos + d.jars.values.flatten()).firstOrNull { it.id == id }
    }

    companion object {
        private const val KEY = "home.cache"
        /** On sign-out: the next user starts with nothing cached. */
        fun clear(store: KeyValueStore) = store.remove(KEY)
    }
}
