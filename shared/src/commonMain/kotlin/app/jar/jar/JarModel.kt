package app.jar.jar

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.circle.Member
import app.jar.note.DraftStore
import app.jar.note.mine
import app.jar.note.EditableNote
import app.jar.note.NoteRepository
import app.jar.seal.Openings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

data class JarState(
    val jar: Jar,
    /** Who reads this jar at opening; empty for private. */
    val readers: List<Member> = emptyList(),
    val summary: JarSummary? = null,
    val streaks: List<Streak> = emptyList(),
    val pendingDrafts: Int = 0,
    /** This jar's unsent notes, editable in place. */
    val drafts: List<app.jar.note.NoteDraft> = emptyList(),
    /** To the start of notes before Openings.start, then to the next opening. */
    val countdown: Duration = Duration.ZERO,
    val notStarted: Boolean = false,
    val editable: List<EditableNote> = emptyList(),
    /** The clock the countdown and edit windows are measured against. */
    val now: Instant = Instant.fromEpochSeconds(0),
    /** A note swiped away that can still be brought back. */
    val deleted: EditableNote? = null,
    val error: Notice? = null,
)

private val UNDO_WINDOW = 5.seconds

class JarModel(
    private val jar: Jar,
    private val jars: JarRepository,
    private val notes: NoteRepository,
    private val drafts: DraftStore,
    /** The signed-in user: only their drafts show here. */
    private val me: String,
    private val clock: Clock,
    private val scope: CoroutineScope,
    /** Outlives the screen; used only to finish a delete when the screen leaves. */
    private val keep: CoroutineScope = scope,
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
                // Local first: waiting drafts show (and can be edited) even when the network calls below fail.
                val mine = drafts.mine(me).filter { it.jarId == jar.id && it.failed == null }
                _state.value = _state.value.copy(drafts = mine, pendingDrafts = mine.size)
                _state.value = _state.value.copy(
                    readers = if (jar.visibility.isShared) jars.members(jar.id) else emptyList(),
                    summary = jars.summary(jar.id),
                    streaks = jars.streaks(jar.id),
                    editable = notes.editable(jar.id).filter { it.id != _state.value.deleted?.id },
                    error = null,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            }
        }
    }

    /** Maker only; empty or null clears the name. */
    fun rename(name: String?) {
        val clean = name?.trim()?.ifEmpty { null }
        scope.launch {
            try {
                jars.rename(jar.id, clean)
                _state.value = _state.value.copy(jar = _state.value.jar.copy(name = clean), error = null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            }
        }
    }

    /** Leaves the jar for good (my sealed notes stay for the others); [onLeft] runs once the server agrees. */
    fun leave(onLeft: () -> Unit) {
        scope.launch {
            try {
                jars.leave(jar.id)
                onLeft()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            }
        }
    }

    private var pendingDelete: Job? = null

    /** Hides [n] now and deletes it after [UNDO_WINDOW] unless [undo] is called; an earlier pending delete is committed first. */
    fun delete(n: EditableNote) {
        commitDelete()
        _state.value = _state.value.copy(editable = _state.value.editable - n, deleted = n)
        pendingDelete = scope.launch {
            delay(UNDO_WINDOW)
            commitDelete()
        }
    }

    /** Commits a pending delete now, in [keep] so it survives the screen's scope ending. */
    fun flush() {
        val n = _state.value.deleted ?: return
        pendingDelete?.cancel(); pendingDelete = null
        _state.value = _state.value.copy(deleted = null)
        keep.launch { send(n) }
    }

    fun undo() {
        val n = _state.value.deleted ?: return
        pendingDelete?.cancel(); pendingDelete = null
        _state.value = _state.value.copy(editable = (_state.value.editable + n).sortedBy { it.createdAt }, deleted = null)
    }

    private suspend fun send(n: EditableNote) {
        try { notes.delete(n) } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            refresh()
        }
    }

    private fun commitDelete() {
        val n = _state.value.deleted ?: return
        pendingDelete?.cancel(); pendingDelete = null
        _state.value = _state.value.copy(deleted = null)
        scope.launch { send(n) }
    }

    private fun JarState.withTime(): JarState {
        val now = clock.now()
        val before = now < Openings.start
        return copy(now = now, notStarted = before, countdown = (if (before) Openings.start else Openings.next(now)) - now)
    }
}
