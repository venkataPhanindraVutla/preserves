package app.jar.account

import app.jar.circle.HomeCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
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

    private val _profile = MutableStateFlow(cachedProfile())
    /** [cachedProfile], as it changes. */
    val profile: StateFlow<Profile?> = _profile.asStateFlow()

    /** The last profile loaded or saved, for screens that open with no signal. */
    fun cachedProfile(): Profile? = store.get(CACHE)?.let { runCatching { Json.decodeFromString(Profile.serializer(), it) }.getOrNull() }

    /** Call after first run saves a name. */
    fun refresh() { again.value++ }

    private val again = MutableStateFlow(0)

    init {
        scope.launch {
            repo.awaitUser() // not a session fit for requests: with no signal and an old token that may never come
            combine(repo.signedInUserId, again) { id, _ -> id }.collectLatest(::route)
        }
    }

    /** The profile as the server has it now. */
    fun keep(p: Profile) {
        store.put(CACHE, Json.encodeToString(Profile.serializer(), p))
        _profile.value = p
    }

    private suspend fun route(uid: String?) {
        if (uid == null) {
            // Signed out, here or by the server since the last launch. A session still being read, or no signal, never gets here.
            store.remove(CACHE); HomeCache.clear(store); _profile.value = null
            _destination.value = Destination.SIGN_IN; return
        }
        // Someone already set up goes straight to Home; the profile is read again behind it.
        val cached = cachedProfile()?.takeIf { it.id == uid && it.displayName.isNotBlank() }
        if (cached != null) _destination.value = Destination.HOME
        val before = _profile.value
        val profile = try {
            repo.myProfile().also { if (_profile.value == before) keep(it) } // else a new name was saved while this was on its way
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { // no signal, or no profile row yet: never crash the launch
            cached
        }
        _destination.value = if (profile == null || profile.displayName.isBlank()) Destination.FIRST_RUN else Destination.HOME
    }

    private companion object { const val CACHE = "profile.cache" }
}
