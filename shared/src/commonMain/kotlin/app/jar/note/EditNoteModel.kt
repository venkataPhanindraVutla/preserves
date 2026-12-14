package app.jar.note

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.jar.Jar
import io.github.jan.supabase.exceptions.HttpRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.io.IOException

/**
 * Edits a note still inside its 24 hours, online only: media is uploaded first (at the same path, so a replaced photo
 * overwrites the old one), then the row is updated. A photo or voice file that is not a new pick is the server's own path
 * and is left alone.
 */
class EditNoteModel(
    private val jar: Jar,
    private val note: EditableNote,
    private val store: DraftStore,
    private val notes: NoteRepository,
) : NoteEditor {
    private val _state = MutableStateFlow(
        DropNoteState(
            NoteDraft(
                note.id, jar.id, jar.kind, note.createdAt, note.body.orEmpty(), note.linkUrl, note.placeName, note.lat, note.lng,
                note.photoPath, note.voicePath,
            ),
            signed = jar.visibility.isShared,
        ),
    )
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
                notes.uploadMedia(path, bucket, store.readFile(file))
                return path
            }
            val photo = media(d.photoFile, note.photoPath, "photos", "photo.jpg")
            val voice = media(d.voiceFile, note.voicePath, "voice", "voice.m4a")
            // A removed attachment's file goes before its path is cleared, while the row still points at it.
            if (photo == null) note.photoPath?.let { notes.removeMedia("photos", it) }
            if (voice == null) note.voicePath?.let { notes.removeMedia("voice", it) }
            val saved = notes.update(note.copy(body = d.body.ifBlank { null }, linkUrl = d.linkUrl, placeName = d.placeName, lat = d.lat, lng = d.lng, photoPath = photo, voicePath = voice))
            if (!saved) _state.value = _state.value.copy(error = Notice(Msg.NOTE_SEALED))
            return saved
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val offline = e is IOException || e is HttpRequestException || e is HttpRequestTimeoutException
            _state.value = _state.value.copy(error = Notice(if (offline) Msg.NO_SIGNAL else Msg.SOMETHING_WRONG))
            return false
        } finally {
            _state.value = _state.value.copy(saving = false)
        }
    }
}
