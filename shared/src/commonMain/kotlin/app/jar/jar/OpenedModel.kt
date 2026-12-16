package app.jar.jar

import app.jar.note.NoteRepository
import app.jar.note.OpenedNote
import kotlin.random.Random
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface OpenedState {
    data object Loading : OpenedState
    /** [notes] are in reading order: by time, or shuffled. */
    data class Ready(val notes: List<OpenedNote>, val index: Int = 0, val shuffled: Boolean = false) : OpenedState
    data object Error : OpenedState
}

/** One person in "Who wrote": [authorId] is null for everyone without a name, counted together. */
data class Writer(val authorId: String?, val name: String?, val isMe: Boolean, val count: Int, val avatar: String? = null)

/** Most notes first, then by name; me by id (my name may be missing too), everyone nameless last as one. */
fun writers(notes: List<OpenedNote>, me: String): List<Writer> {
    val (named, nameless) = notes.partition { it.authorName != null || it.authorId == me }
    val people = named.groupBy { it.authorId }.map { (id, list) -> Writer(id, list.first().authorName, id == me, list.size, list.first().authorAvatar) }
    val strangers = if (nameless.isEmpty()) emptyList() else listOf(Writer(null, null, false, nameless.size))
    return people.sortedWith(compareByDescending<Writer> { it.count }.thenBy { it.name.orEmpty().lowercase() }) + strangers
}

/** The dots to draw: at most [max] around [index]. */
fun dotWindow(count: Int, index: Int, max: Int = 7): IntRange {
    val start = (index - max / 2).coerceIn(0, (count - max).coerceAtLeast(0))
    return start until minOf(count, start + max)
}

/** Loads a jar's opened notes and walks through them. The notes of a person who left show as written by nobody. */
class OpenedModel(private val jarId: String, private val openedAt: Instant, private val notes: NoteRepository, private val scope: CoroutineScope,
    /** Notes I deleted that the server still has. */
    private val hidden: suspend () -> Set<String> = { emptySet() }) {
    private val _state = MutableStateFlow<OpenedState>(OpenedState.Loading)
    val state: StateFlow<OpenedState> = _state.asStateFlow()
    private var byTime = emptyList<OpenedNote>()
    private var job: Job? = null

    init { load() }

    fun retry() { _state.value = OpenedState.Loading; load() }

    private fun load() {
        job?.cancel()
        job = scope.launch {
            _state.value = try {
                val gone = hidden()
                val all = notes.opened(jarId, openedAt)
                byTime = all.filter { it.id !in gone }
                // The jar says notes opened, so nothing back is a failed read (row security, a partial answer), not an empty jar.
                if (all.isEmpty()) OpenedState.Error else OpenedState.Ready(byTime)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                OpenedState.Error
            }
        }
    }

    /** From the first note by time. */
    fun start() { if (_state.value is OpenedState.Ready) _state.value = OpenedState.Ready(byTime) }

    /** Every note once, in an order fixed by [seed], from note 1. */
    fun shuffle(seed: Long) { if (_state.value is OpenedState.Ready) _state.value = OpenedState.Ready(byTime.shuffled(Random(seed)), 0, true) }

    fun next() { (_state.value as? OpenedState.Ready)?.let { openAt(it.index + 1) } }

    fun previous() { (_state.value as? OpenedState.Ready)?.let { openAt(it.index - 1) } }

    /** Out of range is ignored. */
    fun openAt(i: Int) {
        val s = _state.value as? OpenedState.Ready ?: return
        if (i in s.notes.indices) _state.value = s.copy(index = i)
    }
}
