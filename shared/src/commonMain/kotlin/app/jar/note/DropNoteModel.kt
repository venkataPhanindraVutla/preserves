package app.jar.note

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.jar.Jar
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DropNoteState(
    val draft: NoteDraft,
    val problem: DraftProblem? = null,
    val saving: Boolean = false,
    /** Shared jars show the writer's name when opened. */
    val signed: Boolean,
    val error: Notice? = null,
    /** True once the draft is in the store, so its media must stay. */
    val saved: Boolean = false,
)

class DropNoteModel(
    private var jar: Jar,
    private val store: DraftStore,
    private val enqueueUpload: () -> Unit,
    private val clock: Clock,
    private val author: String,
    /** The waiting memory being changed, null for a new one. */
    val initial: NoteDraft? = null,
    /** What was written before Android closed the app. */
    written: NoteDraft? = null,
) : NoteEditor {
    @OptIn(ExperimentalUuidApi::class)
    private val _state = MutableStateFlow(
        DropNoteState(written ?: initial ?: NoteDraft(Uuid.random().toString(), jar.id, jar.kind, clock.now()), signed = jar.visibility.isShared),
    )
    override val state: StateFlow<DropNoteState> = _state.asStateFlow()
    // A draft being edited stays in the store whatever happens to the sheet.
    private val editingDraft = initial != null
    override val keepMedia get() = editingDraft || _state.value.saved
    override val unkept get() = _state.value.let { !it.saved && it.draft.content != (initial ?: NoteDraft("", "", jar.kind, it.draft.writtenAt)).content }
    override val mediaId get() = _state.value.draft.id

    private fun edit(f: (NoteDraft) -> NoteDraft) { _state.value = _state.value.let { it.copy(draft = f(it.draft), problem = null) } }

    /** Puts it in another jar of mine, with everything written and added so far. Not once it is on its way. */
    fun moveTo(to: Jar) {
        if (_state.value.saving || _state.value.saved) return
        jar = to
        edit { it.copy(jarId = to.id, kind = to.kind) }
        _state.value = _state.value.copy(signed = to.visibility.isShared)
    }

    override fun setBody(v: String) = edit { it.copy(body = v) }
    override fun setLink(v: String?) = edit { it.copy(linkUrl = v?.takeIf { s -> s.isNotBlank() }) }
    override fun setPlace(name: String?, lat: Double?, lng: Double?) = edit { it.copy(placeName = name, lat = lat, lng = lng) }
    override fun attachPhoto(file: String?) = edit { it.copy(photoFile = file) }
    override fun attachVoice(file: String?) = edit { it.copy(voiceFile = file) }

    /** Saves the draft, then asks for an upload; the save must land first so nothing is lost if the app dies. */
    override suspend fun submit(): Boolean {
        if (_state.value.saving) return false
        // An edited draft keeps the time it was first written.
        val d = _state.value.draft.let { if (editingDraft) it.copy(edited = true) else it.copy(writtenAt = clock.now()) }.copy(authorId = author, jarName = jar.name)
        d.problem()?.let { _state.value = _state.value.copy(problem = it); return false }
        _state.value = _state.value.copy(draft = d, saving = true, problem = null, error = null)
        try {
            store.save(d)
            _state.value = _state.value.copy(saved = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            return false
        } finally {
            _state.value = _state.value.copy(saving = false)
        }
        enqueueUpload()
        return true
    }
}
