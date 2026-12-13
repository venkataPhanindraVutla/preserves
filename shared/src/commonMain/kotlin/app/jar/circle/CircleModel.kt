package app.jar.circle

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.jar.Jar
import app.jar.jar.JarRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CircleState(val jars: List<Jar> = emptyList(), val members: List<Member> = emptyList(), val loaded: Boolean = false, val error: Notice? = null)

/** One circle's jars and members. */
class CircleModel(private val circle: Circle, private val circles: CircleRepository, private val jars: JarRepository, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(CircleState())
    val state: StateFlow<CircleState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        scope.launch {
            try {
                _state.value = CircleState(jars.jars(circle.id), circles.members(circle.id), loaded = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            }
        }
    }
}
