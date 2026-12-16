package app.jar.note

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.jar.Jar
import io.github.jan.supabase.exceptions.RestException
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Edits a note still inside its 24 hours, online only: media is uploaded first (at the same path, so a replaced photo
 * overwrites the old one), then the row is updated, then a removed file goes. A photo or voice file that is not a new pick is the server's own path
 * and is left alone.
 */
class EditNoteModel(
    private val jar: Jar,
    val note: EditableNote,
    private val store: DraftStore,
    private val notes: NoteRepository,
    private val clock: Clock = Clock.System,
    /** What was written before Android closed the app. */
    written: NoteDraft? = null,
) : NoteEditor {
    private val before = NoteDraft(
        note.id, jar.id, jar.kind, note.createdAt, note.body.orEmpty(), note.linkUrl, note.placeName, note.lat, note.lng,
        note.photoPath, note.voicePath,
    )
    private val _state = MutableStateFlow(DropNoteState(written ?: before, signed = jar.visibility.isShared))
    override val unkept get() = _state.value.draft.content != before.content
    override val state: StateFlow<DropNoteState> = _state.asStateFlow()
    // Not the note's id: a draft of the same note may still be waiting in the store.
    override val keepMedia = false
    override val mediaId = "edit-${note.id}"

    private fun edit(f: (NoteDraft) -> NoteDraft) { _state.value = _state.value.let { it.copy(draft = f(it.draft), problem = null) } }
    override fun setBody(v: String) = edit { it.copy(body = v) }
    override fun setLink(v: String?) = edit { it.copy(linkUrl = v?.takeIf { s -> s.isNotBlank() }) }
    override fun setPlace(name: String?, lat: Double?, lng: Double?) = edit { it.copy(placeName = name, lat = lat, lng = lng) }
    override fun attachPhoto(file: String?) = edit { it.copy(photoFile = file) }
    override fun attachVoice(file: String?) = edit { it.copy(voiceFile = file) }

    override suspend fun submit(): Boolean {
        if (_state.value.saving) return false
        val d = _state.value.draft
        d.problem()?.let { _state.value = _state.value.copy(problem = it); return false }
        _state.value = _state.value.copy(saving = true, problem = null, error = null)
        try {
            val uid = notes.userId()
            suspend fun media(file: String?, old: String?, bucket: String, name: String): String? {
                if (file == null || file == old) return file
                val path = "$uid/${note.id}/$name"
                val bytes = store.readFile(file)
                try {
                    notes.uploadMedia(path, bucket, bytes)
                } catch (e: RestException) {
                    // Storage refuses a file for a note that can no longer change, but also one that is too big or of the wrong kind.
                    val sealed = "row-level security" in e.message.orEmpty() || clock.now() >= note.sealsAt
                    throw if ((e.statusCode == 400 || e.statusCode == 403) && sealed) NoteSealed() else e
                }
                return path
            }
            val photo = media(d.photoFile, note.photoPath, "photos", "photo.jpg")
            val voice = media(d.voiceFile, note.voicePath, "voice", "voice.m4a")
            val saved = notes.update(note.copy(body = d.body.ifBlank { null }, linkUrl = d.linkUrl, placeName = d.placeName, lat = d.lat, lng = d.lng, photoPath = photo, voicePath = voice))
            if (!saved) throw NoteSealed()
            // Only now: a note that had sealed meanwhile keeps its files.
            if (photo == null) note.photoPath?.let { remove("photos", it) }
            if (voice == null) note.voicePath?.let { remove("voice", it) }
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = _state.value.copy(error = if (e is NoteSealed) Notice(Msg.NOTE_SEALED) else e.failure())
            return false
        } finally {
            _state.value = _state.value.copy(saving = false)
        }
    }

    /** The note is already right without the file, so a file that stays behind is nobody's problem. */
    private suspend fun remove(bucket: String, path: String) {
        try { notes.removeMedia(bucket, path) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }
}
