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
import kotlinx.datetime.LocalTime

data class CircleState(val jars: List<Jar> = emptyList(), val members: List<Member> = emptyList(), val loaded: Boolean = false, val error: Notice? = null,
    /** The circle's reminder once changed here; null until then (the route's circle is the starting point). */
    val reminder: Pair<Int, LocalTime>? = null,
    /** No signal: jars and members are the last ones seen. */
    val offline: Boolean = false)

/** One circle's jars and members. */
class CircleModel(private val circle: Circle, private val circles: CircleRepository, private val jars: JarRepository, private val scope: CoroutineScope,
    private val cache: HomeCache? = null,
    /** Runs after a new reminder day/time is saved, so the platform can reschedule that circle. */
    private val onReminderSaved: (circleId: String) -> Unit = {}) {
    private val _state = MutableStateFlow(CircleState())
    val state: StateFlow<CircleState> = _state.asStateFlow()

    init { refresh() }

    /** Saves a new weekly day (1=Mon..7=Sun) and time, then tells the platform to reschedule this circle. */
    fun setReminder(weekday: Int, time: LocalTime) {
        scope.launch {
            try {
                circles.setReminder(circle.id, weekday, time)
                val saved = circles.mine().firstOrNull { it.id == circle.id }
                _state.value = _state.value.copy(reminder = (saved?.reminderWeekday ?: weekday) to (saved?.reminderTime ?: time), error = null)
                onReminderSaved(circle.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            }
        }
    }

    /** Maker only: takes [userId] out of the circle, then reloads the members. */
    fun remove(userId: String) {
        scope.launch {
            try {
                circles.removeMember(circle.id, userId)
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            }
        }
    }

    fun refresh() {
        scope.launch {
            try {
                val j = jars.jars(circle.id)
                val m = circles.members(circle.id)
                cache?.saveCircle(circle.id, j, m)
                _state.value = CircleState(j, m, loaded = true, reminder = _state.value.reminder)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No signal: the last jars and members seen, with a quiet notice.
                val cached = cache?.circle(circle.id)
                _state.value = if (cached == null) _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
                else _state.value.copy(jars = cached.first, members = cached.second, loaded = true, offline = true)
            }
        }
    }
}
