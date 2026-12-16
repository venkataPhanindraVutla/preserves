package app.jar.circle

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.jar.Jar
import app.jar.jar.JarJoinResult
import app.jar.jar.JarRepository
import app.jar.jar.cleanCode
import app.jar.note.failure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CirclesState(
    val circles: List<Circle> = emptyList(),
    val duos: List<Jar> = emptyList(),
    /** How many people each group has, by its id; a group not in here is not counted yet. */
    val people: Map<String, Int> = emptyMap(),
    /** False until the groups were read once, from the phone or the network. */
    val loaded: Boolean = false,
    val joining: Boolean = false,
    val error: Notice? = null,
    /** No signal: the lists are the last ones seen. */
    val offline: Boolean = false,
    /** The circle being left, or deleted, right now. */
    val leaving: String? = null,
    val deleting: String? = null,
    /** The circle last started, or joined by its code, here. */
    val started: String? = null,
    /** Which request the last answer from the server was to ([CirclesModel.refresh]); 0 while the groups are only what this phone remembers. */
    val fresh: Int = 0,
)

class CirclesModel(
    private val circles: CircleRepository, private val jars: JarRepository, private val scope: CoroutineScope, private val cache: HomeCache? = null,
    /** Runs once a join is through, so Home can look for the jars that came with it. */
    private val onJoined: () -> Unit = {},
    /** Runs before a group is left or deleted: why it can't be yet, or null. */
    private val beforeLeaving: suspend (id: String) -> Notice? = { null },
) {
    private val _state = MutableStateFlow(CirclesState())
    val state: StateFlow<CirclesState> = _state.asStateFlow()

    private var asked = 0
    /** The request whose answer shows; a slower answer to an earlier one is dropped. */
    private var answered = 0

    init {
        cache?.home()?.let { (c, d) -> _state.value = CirclesState(circles = c, duos = d, people = cache.people(), loaded = true) }
        refresh()
    }

    /** Reads the groups again. Returns this request's number: once [CirclesState.fresh] reaches it, a group not in the list is not mine any more. */
    fun refresh(): Int { val n = ++asked; run { load(n) }; return n }

    /** The name of a group whose start got no answer, so it may be there all the same, and the groups there were before it. */
    private var unsure: Pair<String, Set<String>>? = null

    /** Starts a group. After a try with no answer it looks first whether that one is there, and uses it. */
    fun create(name: String, onStarted: () -> Unit = {}) = run {
        val clean = name.trim()
        if (!_state.value.loaded) load() // else a group of the same name from before could pass for the new one
        val before = unsure?.takeIf { it.first == clean }?.second
        val made = before?.let { circles.mine().firstOrNull { it.name == clean && it.id !in before } }
        if (before == null) unsure = clean to _state.value.circles.map { it.id }.toSet()
        val id = (made ?: circles.create(clean)).id
        unsure = null
        _state.value = _state.value.copy(started = id)
        onStarted()
        load()
    }

    // [onFailed] gets the reason, for whatever screen the person is on by then.
    fun rename(id: String, name: String, onFailed: (Notice) -> Unit = {}) = run(onFailed) { circles.rename(id, name); load() }

    fun newCode(id: String, onFailed: (Notice) -> Unit = {}) = run(onFailed) { circles.newCode(id); load() }

    fun leave(id: String, onFailed: (Notice) -> Unit = {}, onGone: () -> Unit = {}) = end(id, { it.copy(leaving = id) }, { circles.leave(id) }, onFailed, onGone)

    fun delete(id: String, onFailed: (Notice) -> Unit = {}, onGone: () -> Unit = {}) = end(id, { it.copy(deleting = id) }, { circles.delete(id) }, onFailed, onGone)

    /** Sends a leave or delete once, however often it is tapped. It is done when the server agrees, or when the group turns out to be gone: the answer may have been lost. */
    private fun end(id: String, busy: (CirclesState) -> CirclesState, send: suspend () -> Unit, onFailed: (Notice) -> Unit, onGone: () -> Unit) {
        val s = _state.value
        if (s.leaving != null || s.deleting != null || s.circles.none { it.id == id }) return
        _state.value = busy(s)
        scope.launch {
            val why = beforeLeaving(id) ?: try {
                send()
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: CircleHasNotes) {
                Notice(Msg.GROUP_HAS_NOTES)
            } catch (e: Exception) {
                e.failure().takeUnless { isGone(id) }
            }
            if (why == null) {
                answered = ++asked // an answer already on its way still has it
                cache?.forgetCircle(id)
                _state.value = _state.value.let { it.copy(circles = it.circles.filter { c -> c.id != id }) }
            }
            _state.value = _state.value.copy(leaving = null, deleting = null)
            if (why == null) onGone() else onFailed(why)
            refresh()
        }
    }

    private suspend fun isGone(id: String) = try {
        circles.mine().none { it.id == id }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    fun join(code: String) = run {
        val joined = cleanCode(code)
        val notice = when (circles.join(joined)) {
            JoinResult.Joined -> null
            JoinResult.AlreadyMember -> Notice(Msg.ALREADY_MEMBER)
            JoinResult.NotFound -> Notice(Msg.NO_CIRCLE_WITH_CODE)
            JoinResult.TooManyTries -> Notice(Msg.TOO_MANY_JOIN_TRIES)
        }
        if (notice == null || notice.msg == Msg.ALREADY_MEMBER) onJoined() // already in: the first answer to this join may have been lost
        load(joined = joined); _state.value = _state.value.copy(error = notice)
    }

    fun joinDuo(code: String) = run {
        val notice = when (jars.join(cleanCode(code))) {
            JarJoinResult.Joined -> null
            JarJoinResult.AlreadyMember -> Notice(Msg.ALREADY_MEMBER)
            JarJoinResult.NotFound -> Notice(Msg.NO_JAR_WITH_CODE)
            JarJoinResult.Full -> Notice(Msg.JAR_FULL)
            JarJoinResult.TooManyTries -> Notice(Msg.TOO_MANY_JOIN_TRIES)
        }
        if (notice == null || notice.msg == Msg.ALREADY_MEMBER) onJoined()
        load(); _state.value = _state.value.copy(error = notice)
    }

    /** [joined] is the code just used: its group becomes [CirclesState.started] in the same step as it appears in the list. */
    private suspend fun load(n: Int = ++asked, joined: String? = null) {
        val (c, d, people) = try {
            Triple(circles.mine(), jars.duos(), circles.counts())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (n < answered) return
            // No signal: the last lists seen, with a quiet notice rather than an error.
            val (c, d) = cache?.home() ?: throw e
            _state.value = _state.value.copy(circles = c, duos = d, people = cache.people(), loaded = true, offline = true)
            return
        }
        if (n < answered) return
        answered = n
        cache?.saveHome(c, d, people)
        val started = c.firstOrNull { it.code == joined }?.id ?: _state.value.started
        _state.value = _state.value.copy(circles = c, duos = d, people = people, loaded = true, offline = false, started = started, fresh = n)
    }

    private fun run(onFailed: (Notice) -> Unit = { _state.value = _state.value.copy(error = it) }, block: suspend () -> Unit) {
        _state.value = _state.value.copy(joining = true, error = null)
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onFailed(e.failure())
            } finally {
                _state.value = _state.value.copy(joining = false)
            }
        }
    }
}
