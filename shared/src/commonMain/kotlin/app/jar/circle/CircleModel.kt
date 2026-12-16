package app.jar.circle

import app.jar.account.Notice
import app.jar.note.failure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalTime

data class CircleState(val members: List<Member> = emptyList(), val loaded: Boolean = false,
    /** Why the people could not be read, when none were ever seen. */
    val error: Notice? = null,
    /** The circle's reminder once changed here; null until then (the route's circle is the starting point). */
    val reminder: Pair<Int, LocalTime>? = null,
    /** No signal: the people are the last ones seen. */
    val offline: Boolean = false)

/** One circle's people and reminder; its jars come from Home's list. */
class CircleModel(private val circle: Circle, private val circles: CircleRepository, private val scope: CoroutineScope,
    private val cache: HomeCache? = null,
    /** Told why a removal or a new reminder did not work. */
    private val onFailed: (Notice) -> Unit = {},
    /** Runs once someone is out: the server changes the group's code and counts with it. */
    private val onRemoved: () -> Unit = {},
    /** Runs after a new reminder day/time is saved, so the platform can reschedule that circle. */
    private val onReminderSaved: (circleId: String) -> Unit = {}) {
    private val _state = MutableStateFlow(CircleState())
    val state: StateFlow<CircleState> = _state.asStateFlow()

    private var asked = 0
    /** The request whose answer shows; a slower answer to an earlier one is dropped. */
    private var answered = 0

    init {
        // Who was last seen shows at once; the network's answer replaces it.
        cache?.members(circle.id)?.let { _state.value = CircleState(it, loaded = true) }
        refresh()
    }

    /** Saves a new weekly day (1=Mon..7=Sun) and time, then tells the platform to reschedule this circle. */
    fun setReminder(weekday: Int, time: LocalTime) {
        scope.launch {
            try {
                circles.setReminder(circle.id, weekday, time)
                // Saved by now, whether or not it can be read back.
                val saved = try { circles.mine().firstOrNull { it.id == circle.id } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                _state.value = _state.value.copy(reminder = (saved?.reminderWeekday ?: weekday) to (saved?.reminderTime ?: time))
                onReminderSaved(circle.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onFailed(e.failure())
            }
        }
    }

    /** Maker only: takes [userId] out of the circle, then reloads the members. */
    fun remove(userId: String) {
        scope.launch {
            try {
                circles.removeMember(circle.id, userId)
                answered = ++asked // an answer already on its way still has them
                _state.value = _state.value.let { s -> s.copy(members = s.members.filter { it.userId != userId }) }
                refresh()
                onRemoved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onFailed(e.failure())
            }
        }
    }

    fun refresh() {
        val n = ++asked
        _state.value = _state.value.copy(error = null)
        scope.launch {
            try {
                val m = circles.members(circle.id)
                if (n < answered) return@launch
                answered = n
                cache?.saveMembers(circle.id, m)
                _state.value = _state.value.copy(members = m, loaded = true, offline = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (n < answered) return@launch
                // No signal: the last people seen stay, with a quiet notice; an error only when there are none.
                _state.value = if (_state.value.loaded) _state.value.copy(offline = true)
                else _state.value.copy(error = e.failure())
            }
        }
    }
}
