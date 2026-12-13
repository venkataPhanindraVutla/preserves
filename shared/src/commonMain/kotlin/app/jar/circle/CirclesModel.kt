package app.jar.circle

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.jar.Jar
import app.jar.jar.JarJoinResult
import app.jar.jar.JarRepository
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
)

class CirclesModel(private val circles: CircleRepository, private val jars: JarRepository, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(CirclesState())
    val state: StateFlow<CirclesState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() = run { load() }

    fun create(name: String) = run { circles.create(name); load() }

    fun leave(id: String) = run { circles.leave(id); load() }

    fun join(code: String) = run {
        val notice = when (circles.join(clean(code))) {
            JoinResult.Joined -> null
            JoinResult.AlreadyMember -> Notice(Msg.ALREADY_MEMBER)
            JoinResult.NotFound -> Notice(Msg.NO_CIRCLE_WITH_CODE)
            JoinResult.TooManyTries -> Notice(Msg.TOO_MANY_JOIN_TRIES)
        }
        load(); _state.value = _state.value.copy(error = notice)
    }

    fun joinDuo(code: String) = run {
        val notice = when (jars.join(clean(code))) {
            JarJoinResult.Joined -> null
            JarJoinResult.AlreadyMember -> Notice(Msg.ALREADY_MEMBER)
            JarJoinResult.NotFound -> Notice(Msg.NO_JAR_WITH_CODE)
            JarJoinResult.Full -> Notice(Msg.JAR_FULL)
            JarJoinResult.TooManyTries -> Notice(Msg.TOO_MANY_JOIN_TRIES)
        }
        load(); _state.value = _state.value.copy(error = notice)
    }

    private fun clean(code: String) = code.trim().uppercase()

    private suspend fun load() {
        _state.value = _state.value.copy(circles = circles.mine(), duos = jars.duos())
    }

    private fun run(block: suspend () -> Unit) {
        _state.value = _state.value.copy(joining = true, error = null)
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
