package app.jar.note

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.StateFlow

/** What the note sheet drives: a new drop ([DropNoteModel]) or an edit inside the 24 hours ([EditNoteModel]). */
interface NoteEditor {
    val state: StateFlow<DropNoteState>
    /** The draft folder the platform writes picked photo and voice files into. */
    val mediaId: String
    /** True while the draft folder must outlive the sheet (the note was saved to the store). */
    val keepMedia: Boolean
    /** Something was added or changed that closing now would lose. */
    val unkept: Boolean
    fun setBody(v: String)
    fun setLink(v: String?)
    fun setPlace(name: String?, lat: Double?, lng: Double?)
    fun attachPhoto(file: String?)
    fun attachVoice(file: String?)
    /** True when the note was saved (a drop) or updated (an edit). */
    suspend fun submit(): Boolean
}

/** The photo of one memory: [pick] opens the picker; [preview] is null until it is read, or when this phone does not have it. */
class PhotoPick(val preview: ImageBitmap? = null, val problem: String? = null, val pick: () -> Unit = {})

/** The voice of one memory. [seconds] is set while it records. [record] starts and stops recording; [hear] plays and stops it, null when this phone does not have it. */
class VoicePick(val seconds: Int? = null, val playing: Boolean = false, val problem: String? = null, val record: () -> Unit = {}, val hear: (() -> Unit)? = null)

/**
 * The platform's pickers, which the composer draws the buttons for. Each gets the current file name (null for none) and
 * reports a new one. Files are named relative to the draft store. [place] is a map with its pin in the middle.
 */
class NoteMedia(
    val photo: @Composable (file: String?, onFile: (String?) -> Unit) -> PhotoPick,
    val voice: @Composable (file: String?, onFile: (String?) -> Unit) -> VoicePick,
    val place: @Composable (lat: Double?, lng: Double?, onMove: (Double, Double) -> Unit, modifier: Modifier) -> Unit,
) {
    companion object {
        /** Where a platform has no pickers. */
        val None = NoteMedia({ _, _ -> PhotoPick() }, { _, _ -> VoicePick() }, { _, _, _, _ -> })
    }
}

/** Call when the sheet closes: deletes picked media unless the draft was saved (or is a draft being edited). */
suspend fun NoteEditor.release(store: DraftStore) { if (!keepMedia) store.remove(mediaId) }
