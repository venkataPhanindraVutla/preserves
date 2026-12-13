package app.jar.account

import app.jar.circle.HomeCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

enum class Destination { LOADING, SIGN_IN, FIRST_RUN, HOME }

/** Decides the first screen. Keeps the last good profile so a signed-in user with no signal still lands on Home. */
class SessionGate(private val repo: AuthRepository, private val store: KeyValueStore, private val scope: CoroutineScope) {
    private val _destination = MutableStateFlow(Destination.LOADING)
    val destination: StateFlow<Destination> = _destination.asStateFlow()

    init {
        scope.launch {
            repo.awaitLoaded()
            repo.signedInUserId.collect { route(it) }
        }
    }

    /** The last profile loaded, for screens that open with no signal. */
    fun cachedProfile(): Profile? = store.get(CACHE)?.let { runCatching { Json.decodeFromString(Profile.serializer(), it) }.getOrNull() }

    /** Call after first run saves a name. */
    fun refresh() { scope.launch { route(repo.signedInUserId.value) } }

    private var hadUser = false

    private suspend fun route(uid: String?) {
        if (uid == null) {
            // Only a real sign-out (an id, then none) drops the cache; a launch still reading its session keeps it.
            if (hadUser) { store.remove(CACHE); HomeCache.clear(store) }
            _destination.value = Destination.SIGN_IN; return
        }
        hadUser = true
        val profile = try {
            repo.myProfile().also { store.put(CACHE, Json.encodeToString(Profile.serializer(), it)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { // no signal, or no profile row yet: never crash the launch
            cachedProfile()?.takeIf { it.id == uid }
        }
        _destination.value = if (profile == null || profile.displayName.isBlank()) Destination.FIRST_RUN else Destination.HOME
    }

    private companion object { const val CACHE = "profile.cache" }
}
