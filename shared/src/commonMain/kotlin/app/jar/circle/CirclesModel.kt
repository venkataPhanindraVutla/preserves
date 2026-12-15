package app.jar.circle

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.jar.Jar
import app.jar.jar.JarJoinResult
import app.jar.jar.JarRepository
import app.jar.jar.cleanCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CirclesState(
    val circles: List<Circle> = emptyList(),
    val duos: List<Jar> = emptyList(),
    val joining: Boolean = false,
    val error: Notice? = null,
    /** No signal: the lists are the last ones seen. */
    val offline: Boolean = false,
    /** The circle whose delete was refused because its jars hold notes: the sheet offers Leave instead. */
    val hasNotes: String? = null,
)

class CirclesModel(private val circles: CircleRepository, private val jars: JarRepository, private val scope: CoroutineScope, private val cache: HomeCache? = null) {
    private val _state = MutableStateFlow(CirclesState())
    val state: StateFlow<CirclesState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() = run { load() }

    fun create(name: String) = run { circles.create(name); load() }

    fun leave(id: String) = run { circles.leave(id); load() }

    fun rename(id: String, name: String) = run { circles.rename(id, name); load() }

    fun newCode(id: String) = run { circles.newCode(id); load() }

    fun delete(id: String) = run {
        try {
            circles.delete(id); load()
        } catch (e: CircleHasNotes) {
            _state.value = _state.value.copy(hasNotes = id)
        }
    }

    fun join(code: String) = run {
        val notice = when (circles.join(cleanCode(code))) {
            JoinResult.Joined -> null
            JoinResult.AlreadyMember -> Notice(Msg.ALREADY_MEMBER)
            JoinResult.NotFound -> Notice(Msg.NO_CIRCLE_WITH_CODE)
            JoinResult.TooManyTries -> Notice(Msg.TOO_MANY_JOIN_TRIES)
        }
        load(); _state.value = _state.value.copy(error = notice)
    }

    fun joinDuo(code: String) = run {
        val notice = when (jars.join(cleanCode(code))) {
            JarJoinResult.Joined -> null
            JarJoinResult.AlreadyMember -> Notice(Msg.ALREADY_MEMBER)
            JarJoinResult.NotFound -> Notice(Msg.NO_JAR_WITH_CODE)
            JarJoinResult.Full -> Notice(Msg.JAR_FULL)
            JarJoinResult.TooManyTries -> Notice(Msg.TOO_MANY_JOIN_TRIES)
        }
        load(); _state.value = _state.value.copy(error = notice)
    }

    private suspend fun load() {
        val (c, d) = try {
            circles.mine() to jars.duos()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No signal: the last lists seen, with a quiet notice rather than an error.
            val (c, d) = cache?.home() ?: throw e
            _state.value = _state.value.copy(circles = c, duos = d, offline = true)
            return
        }
        cache?.saveHome(c, d)
        _state.value = _state.value.copy(circles = c, duos = d, offline = false)
    }

    private fun run(block: suspend () -> Unit) {
        _state.value = _state.value.copy(joining = true, error = null, hasNotes = null)
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            } finally {
                _state.value = _state.value.copy(joining = false)
            }
        }
    }
}
