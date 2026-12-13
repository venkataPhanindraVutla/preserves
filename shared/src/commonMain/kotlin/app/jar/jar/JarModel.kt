package app.jar.jar

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.circle.Member
import app.jar.note.DraftStore
import app.jar.note.EditableNote
import app.jar.note.NoteRepository
import app.jar.seal.Openings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

data class JarState(
    val jar: Jar,
    /** Who reads this jar at opening; empty for private. */
    val readers: List<Member> = emptyList(),
    val summary: JarSummary? = null,
    val streaks: List<Streak> = emptyList(),
    val pendingDrafts: Int = 0,
    /** To the start of notes before 2027-01-01, then to the next opening. */
    val countdown: Duration = Duration.ZERO,
    val notStarted: Boolean = false,
    val editable: List<EditableNote> = emptyList(),
    val error: Notice? = null,
)

class JarModel(
    private val jar: Jar,
    private val jars: JarRepository,
    private val notes: NoteRepository,
    private val drafts: DraftStore,
    private val clock: Clock,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(JarState(jar).withTime())
    val state: StateFlow<JarState> = _state.asStateFlow()

    init {
        scope.launch { while (true) { delay(1.seconds); _state.value = _state.value.withTime() } }
        refresh()
    }

    fun refresh() {
        scope.launch {
            try {
                _state.value = _state.value.copy(
                    readers = if (jar.visibility.isShared) jars.members(jar.id) else emptyList(),
                    summary = jars.summary(jar.id),
                    streaks = jars.streaks(jar.id),
                    editable = notes.editable(jar.id),
                    pendingDrafts = drafts.all().count { it.jarId == jar.id && it.failed == null },
                    error = null,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            }
        }
    }

    private fun JarState.withTime(): JarState {
        val now = clock.now()
        val before = now < Openings.start
        return copy(notStarted = before, countdown = (if (before) Openings.start else Openings.next(now)) - now)
    }
}
