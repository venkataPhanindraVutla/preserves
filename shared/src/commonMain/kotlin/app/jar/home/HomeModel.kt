package app.jar.home

import app.jar.account.Notice
import app.jar.circle.HomeCache
import app.jar.jar.HomeJar
import app.jar.jar.JarRepository
import app.jar.jar.isOpened
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.note.failure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Instant

data class HomeState(
    val jars: List<HomeJar> = emptyList(),
    /** No signal: the jars are the last ones seen. */
    val offline: Boolean = false,
    /** An answer that brings jars is still on its way: the first one, or the one after a join. [jars] are then not all of them. */
    val loading: Boolean = true,
    val error: Notice? = null,
    /** Which request the last answer from the server was to ([HomeModel.refresh]); 0 while the jars are only what this phone remembers. */
    val fresh: Int = 0,
)

/** Home's groups of jars, in the order they show. */
enum class HomeSection { OpenNow, Waiting, Added, NobodyJoined }

/** A two-person jar nobody has joined: it needs its invite before a note. */
val HomeJar.needsFriend get() = visibility == Visibility.Duo && memberCount < 2 && code != null

/** Every jar in one section, empty sections left out; the order within a section is [jars]'s. */
fun homeSections(jars: List<HomeJar>, now: Instant): List<Pair<HomeSection, List<HomeJar>>> = jars.groupBy {
    when {
        it.isOpened(now) -> HomeSection.OpenNow
        it.needsFriend -> HomeSection.NobodyJoined
        it.myDropped -> HomeSection.Added
        else -> HomeSection.Waiting
    }
}.toList().sortedBy { it.first }

class HomeModel(private val jars: JarRepository, private val cache: HomeCache, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    /** False until there is an answer to show, an empty list included, and again while a joined jar is awaited. */
    private var shown = false
    private var asked = 0
    /** The request whose answer shows; a slower answer to an earlier one is dropped. */
    private var answered = 0
    /** Jars started here, with the last request made before each: an answer to that one or an earlier one may not know it. */
    private var started = listOf<Pair<Int, HomeJar>>()

    init {
        // What was last seen shows at once; the network's answer replaces it.
        cache.homeJars()?.let { show(it, offline = false) }
        refresh()
    }

    /** Reads the list again. Returns this request's number: once [HomeState.fresh] reaches it, a jar not in the list is not mine any more. */
    fun refresh(): Int {
        val n = ++asked
        _state.value = _state.value.copy(loading = !shown, error = null)
        scope.launch {
            try {
                val mine = jars.mine()
                if (n < answered) return@launch
                answered = n
                started = started.filter { (at, _) -> at >= n }
                val list = withStarted(mine)
                cache.saveHomeJars(list)
                show(list, offline = false)
                _state.value = _state.value.copy(fresh = n)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (n < answered) return@launch
                // No signal: the last jars seen, with a quiet notice; an error only when there is nothing to show.
                val cached = cache.homeJars()?.takeIf { shown || it.isNotEmpty() }
                if (cached != null) show(withStarted(cached), offline = true)
                else _state.value = _state.value.copy(loading = false, error = e.failure())
            }
        }
        return n
    }

    /** A jar just started on this phone: shown at once, then read again with the rest. */
    fun add(jar: HomeJar) {
        started = started + (asked to jar)
        change(withStarted(_state.value.jars))
    }

    /** Jars I just left or deleted go from the list at once, with no signal too. */
    fun forget(gone: (HomeJar) -> Boolean) {
        answered = ++asked // an answer already on its way still has them
        started = started.filterNot { gone(it.second) }
        change(_state.value.jars.filterNot(gone))
    }

    private fun withStarted(list: List<HomeJar>) = list + started.map { it.second }.filter { s -> list.none { it.id == s.id } }

    /** Only a list known to be whole is kept and shown as the answer. */
    private fun change(list: List<HomeJar>) {
        if (shown) { cache.saveHomeJars(list); show(list, offline = false) } else _state.value = _state.value.copy(jars = list)
        refresh()
    }

    /** A jar or group was just joined: what shows is no longer the whole answer. */
    fun awaitJars() {
        answered = ++asked
        shown = false
        refresh()
    }

    private fun show(list: List<HomeJar>, offline: Boolean) {
        shown = true
        val kindOrder = JarKind.entries
        val sorted = list.sortedWith(
            compareBy<HomeJar> { it.myDropped }.thenBy { it.nextOpening }.thenBy { kindOrder.indexOf(it.kind) }
                .thenBy { it.name.orEmpty().lowercase() }.thenBy { it.id },
        )
        _state.value = _state.value.copy(jars = sorted, offline = offline, loading = false, error = null)
    }
}
