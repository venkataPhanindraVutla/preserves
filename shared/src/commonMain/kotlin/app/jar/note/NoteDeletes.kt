package app.jar.note

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.jar.Jar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** A note its author deleted, kept on the phone until the server has done it. */
@Serializable
data class NoteDelete(
    val note: EditableNote,
    val jar: Jar,
    val userId: String,
    /** It could not be deleted any more, and the person is still to be told. */
    val refused: Boolean = false,
)

/**
 * Deletes the person asked for: stored at once, sent when Undo is over, and tried again until the server has done them.
 * One for the whole app, shared by the screens and the upload worker, so none of them sends what can still be undone.
 * Each belongs to the [user] who asked and is never sent as another.
 */
class NoteDeletes(
    private val store: DraftStore, private val notes: NoteRepository, private val user: () -> String?,
    /** Asks the platform to run [send] when there is a network, even with the app closed. */
    private val enqueue: () -> Unit = {},
) {
    /** Still showing Undo. Not stored: once the app is gone nobody can tap it. */
    private val undoable = MutableStateFlow(emptySet<String>())
    /** Keeps a tap and its Undo in order. */
    private val storing = Mutex()
    private val sending = Mutex()

    private val _refusals = MutableStateFlow(0)
    /** Goes up each time there is something new in [refused]. */
    val refusals: StateFlow<Int> = _refusals.asStateFlow()

    /** Nobody sends [id] until [release]. */
    fun hold(id: String) = undoable.update { it + id }
    fun release(id: String) { undoable.update { it - id }; enqueue() }

    suspend fun add(d: NoteDelete) = storing.withLock { store.saveDelete(d) }
    // Stays held: with nothing stored there is nothing to send, and letting go could let go of the same note deleted again.
    suspend fun undo(id: String) = forget(id)
    suspend fun forget(id: String) = storing.withLock { store.removeDelete(id) }

    private suspend fun mine() = user().let { me -> storing.withLock { store.deletes() }.filter { it.userId == me } }
    suspend fun waiting() = mine().filter { !it.refused }
    suspend fun refused() = mine().filter { it.refused }

    /** Sends what waits, or only [which], one after another. Null when none of it waits any more, else why the last one still does. */
    suspend fun send(which: (NoteDelete) -> Boolean = { true }): Notice? = sending.withLock {
        var failed: Notice? = null
        for (d in waiting().filter(which)) {
            val id = d.note.id
            // Looked up again: it may have been undone, or someone else signed in, while the one before was on its way.
            if (id in undoable.value || waiting().none { it.note.id == id }) continue
            try {
                notes.delete(d.note)
                // Answered as someone else, who can't see the note: that says nothing about it.
                if (user() != d.userId) return@withLock Notice(Msg.SOMETHING_WRONG)
                store.remove(id) // its draft, kept for a photo to try again, would add the note again
                forget(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoteSealed) {
                if (user() != d.userId) return@withLock Notice(Msg.SOMETHING_WRONG)
                // Not marked (a full disk): it waits, and is refused again.
                try { add(d.copy(refused = true)) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
                _refusals.update { it + 1 }
            } catch (e: Exception) {
                failed = e.failure()
                if (e.isNetwork()) break
            }
        }
        failed
    }
}
