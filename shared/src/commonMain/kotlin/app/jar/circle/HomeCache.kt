package app.jar.circle

import app.jar.account.KeyValueStore
import app.jar.jar.HomeJar
import app.jar.jar.Jar
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The last circles, duo jars, and each circle's members seen online, so Home, a circle and a jar still open
 * with no signal. Holds one user's lists; another user's are never shown.
 * [signedIn] is false once [me] has signed out: an answer still on its way then must not bring the lists back.
 */
class HomeCache(private val store: KeyValueStore, private val me: String, private val signedIn: () -> Boolean = { true }) {
    @Serializable
    private data class Data(
        val owner: String,
        val circles: List<Circle> = emptyList(),
        val duos: List<Jar> = emptyList(),
        val members: Map<String, List<Member>> = emptyMap(),
        val homeJars: List<HomeJar>? = null,
        val people: Map<String, Int> = emptyMap(),
    )

    private fun read(): Data? = store.get(KEY)
        ?.let { runCatching { json.decodeFromString(Data.serializer(), it) }.getOrNull() }
        ?.takeIf { it.owner == me }

    private fun update(f: (Data) -> Data) {
        if (signedIn()) store.put(KEY, Json.encodeToString(Data.serializer(), f(read() ?: Data(me))))
    }

    /** The circles and duo jars, or null if Home never loaded for this user. */
    fun home(): Pair<List<Circle>, List<Jar>>? = read()?.let { it.circles to it.duos }
    /** How many people each circle had when it was last read. */
    fun people(): Map<String, Int> = read()?.people.orEmpty()
    fun saveHome(circles: List<Circle>, duos: List<Jar>, people: Map<String, Int> = emptyMap()) = update { it.copy(circles = circles, duos = duos, people = people) }

    /** Home's jars, or null if they never loaded for this user. */
    fun homeJars(): List<HomeJar>? = read()?.homeJars
    fun saveHomeJars(jars: List<HomeJar>) = update { it.copy(homeJars = jars) }

    /** A circle's members, or null if that circle never loaded. */
    fun members(id: String): List<Member>? = read()?.members?.get(id)
    fun saveMembers(id: String, members: List<Member>) = update { it.copy(members = it.members + (id to members)) }

    /** A jar that is gone for me, wherever else it was kept; Home's own list is saved by its model. */
    fun forgetJar(id: String) = update { d -> d.copy(duos = d.duos.filter { it.id != id }) }
    fun forgetCircle(id: String) =
        update { d -> d.copy(circles = d.circles.filter { it.id != id }, people = d.people - id, members = d.members - id) }

    /** Home's list first: it is the freshest (renames, seats). */
    fun jar(id: String): Jar? = read()?.let { d ->
        d.homeJars?.firstOrNull { it.id == id }?.toJar() ?: d.duos.firstOrNull { it.id == id }
    }

    companion object {
        private const val KEY = "home.cache"
        private val json = Json { ignoreUnknownKeys = true } // an older version may have kept more
        /** On sign-out: the next user starts with nothing cached. */
        fun clear(store: KeyValueStore) = store.remove(KEY)
    }
}
