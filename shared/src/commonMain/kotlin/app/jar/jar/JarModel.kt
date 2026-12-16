package app.jar.jar

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.circle.Member
import app.jar.note.DraftStore
import app.jar.note.NoteDelete
import app.jar.note.NoteDeletes
import app.jar.note.mine
import app.jar.note.EditableNote
import app.jar.note.NoteRepository
import app.jar.note.failure
import app.jar.seal.Openings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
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
    /** Notes of mine the server would not take, kept until I delete them. */
    val refused: List<app.jar.note.NoteDraft> = emptyList(),
    val notStarted: Boolean = false,
    val editable: List<EditableNote> = emptyList(),
    /** The clock the edit windows are measured against. */
    val now: Instant = Instant.fromEpochSeconds(0),
    /** A note swiped away that can still be brought back. */
    val deleted: EditableNote? = null,
    val error: Notice? = null,
    /** The leave is on its way. */
    val leaving: Boolean = false,
    /** Why the jar's people and counts could not be read; they stay as last seen, or missing if they never loaded. */
    val loadError: Notice? = null,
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
    /** Outlives the screen: a rename, leave or delete the person confirmed finishes here even when the jar opens and the screen goes. */
    private val keep: CoroutineScope = scope,
    /** Runs once the server accepts a new name, so the lists that show it can reload. */
    private val onRenamed: () -> Unit = {},
    /** The app has one for all its jars. */
    private val deletes: NoteDeletes = NoteDeletes(drafts, notes, { me }),
    /** Also told why something did not work: the screen showing [JarState.error] may have gone by then. */
    private val onFailed: (Notice) -> Unit = {},
) {
    private val _state = MutableStateFlow(JarState(jar).withTime())
    val state: StateFlow<JarState> = _state.asStateFlow()

    private var asked = 0
    /** The request whose answer shows; a slower answer to an earlier one is dropped. */
    private var answered = 0

    /** Notes the server has listed. A draft can outlive its upload for a while, and is not waiting then. */
    private val arrived = mutableSetOf<String>()

    private fun JarState.waiting(all: List<app.jar.note.NoteDraft>) = all.filter { it.id !in arrived }.let { copy(drafts = it, pendingDrafts = it.size) }

    init {
        scope.launch { while (true) { delay(1.seconds); _state.update { it.withTime() } } }
        refresh()
    }

    /** Loads again after a failed first load, showing the placeholders meanwhile. */
    fun retry() {
        _state.update { it.copy(loadError = null) }
        refresh()
    }

    fun refresh() {
        val n = ++asked
        scope.launch {
            try {
                // Local first: waiting drafts show (and can be edited) even when the network calls below fail.
                val (mine, refused) = drafts.mine(me).filter { it.jarId == jar.id }.partition { it.failed == null }
                _state.update { it.copy(refused = refused).waiting(mine) }
                // Looked up before and after: one that is done meanwhile may still be in the list that was on its way.
                val gone = deletes.waiting()
                // All read before any of it is written: a delete, an undo or a new name made while waiting stays as it is by then.
                val readers = if (jar.visibility.isShared) jars.members(jar.id) else emptyList()
                val summary = jars.summary(jar.id)
                val streaks = jars.streaks(jar.id)
                val editable = notes.editable(jar.id)
                val hidden = (gone + deletes.waiting()).map { it.note.id }
                arrived += editable.map { it.id }
                if (n < answered) return@launch
                answered = n
                _state.update { s ->
                    s.copy(readers = readers, summary = summary, streaks = streaks, editable = editable.filter { it.id != s.deleted?.id && it.id !in hidden }, loadError = null).waiting(s.drafts)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (n < answered) return@launch
                _state.update { it.copy(loadError = e.failure()) }
            }
        }
    }

    /** Maker only; empty or null clears the name. */
    fun rename(name: String?) {
        val clean = name?.trim()?.ifEmpty { null }
        _state.update { it.copy(error = null) }
        keep.launch {
            try {
                jars.rename(jar.id, clean)
                _state.update { it.copy(jar = it.jar.copy(name = clean)) }
                onRenamed()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e.failure())
            }
        }
    }

    /**
     * Leaves the jar for good (my sealed notes stay for the others), sent once however often it is tapped. Notes I deleted go first:
     * outside the jar I can't delete them any more, so with one that can't be sent I stay. [onLeft] runs once the
     * server agrees, or when the jar turns out to be gone (the answer may have been lost), even if the screen has gone by then.
     */
    fun leave(onLeft: () -> Unit) {
        if (_state.value.leaving) return
        settle()
        _state.update { it.copy(leaving = true, error = null) }
        keep.launch {
            deletes.send { it.jar.id == jar.id }?.let { why ->
                _state.update { it.copy(leaving = false) }
                return@launch fail(why)
            }
            try {
                jars.leave(jar.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isGone()) {
                    _state.update { it.copy(leaving = false) }
                    return@launch fail(e.failure())
                }
            }
            onLeft()
        }
    }

    private suspend fun isGone() = try {
        jars.mine().none { it.id == jar.id }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private fun fail(why: Notice) {
        _state.update { it.copy(error = why) }
        onFailed(why)
    }

    /** Deletes a note the server would not take: this phone has the only copy. */
    fun deleteRefused(d: app.jar.note.NoteDraft) {
        _state.update { it.copy(refused = it.refused - d) }
        keep.launch { drafts.remove(d.id); refresh() }
    }

    private var pendingDelete: Job? = null

    /** Hides [n] now and deletes it after [UNDO_WINDOW] unless [undo] is called; an earlier pending delete is committed first. On the phone at once, so nothing that happens to the app loses it. */
    fun delete(n: EditableNote) {
        flush()
        _state.update { it.copy(editable = it.editable - n, deleted = n, error = null) }
        deletes.hold(n.id)
        keep.launch {
            try {
                deletes.add(NoteDelete(n, _state.value.jar, me))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // not kept, so not promised
                if (_state.value.deleted == n) undo()
                fail(Notice(Msg.SOMETHING_WRONG))
            }
        }
        pendingDelete = scope.launch {
            delay(UNDO_WINDOW)
            flush()
        }
    }

    /** The end of Undo, if one is offered; null when none was. */
    private fun settle(): EditableNote? = _state.value.deleted?.also { n ->
        pendingDelete?.cancel(); pendingDelete = null
        _state.update { it.copy(deleted = null) }
        deletes.release(n.id)
    }

    /** Commits a pending delete now, in [keep]: the screen may leave (the jar opened) while the request runs, and that must not cancel it. */
    fun flush() {
        val n = settle() ?: return
        keep.launch {
            deletes.send() // what can't go now waits, and goes later
            if (deletes.refused().any { it.note.id == n.id }) _state.update { it.copy(error = Notice(Msg.NOTE_SEALED)) }
            answered = ++asked // an answer already on its way is from before this
            refresh()
        }
    }

    fun undo() {
        val n = _state.value.deleted ?: return
        pendingDelete?.cancel(); pendingDelete = null
        _state.update { it.copy(editable = (it.editable + n).sortedBy { e -> e.createdAt }, deleted = null) }
        keep.launch { deletes.undo(n.id) }
    }

    private fun JarState.withTime(): JarState {
        val now = clock.now()
        val before = now < Openings.start
        return copy(now = now, notStarted = before)
    }
}
