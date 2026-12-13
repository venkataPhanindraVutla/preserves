package app.jar.note

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.StateFlow

/** What the note sheet drives: a new drop ([DropNoteModel]) or an edit inside the 24 hours ([EditNoteModel]). */
interface NoteEditor {
    val state: StateFlow<DropNoteState>
    /** The draft folder the platform writes picked photo and voice files into. */
    val mediaId: String
    fun setBody(v: String)
    fun setLink(v: String?)
    fun setPlace(name: String?, lat: Double?, lng: Double?)
    fun attachPhoto(file: String?)
    fun attachVoice(file: String?)
    /** True when the note was saved (a drop) or updated (an edit). */
    suspend fun submit(): Boolean
}

/**
 * The platform's attachment pickers, drawn by the sheet where the kind allows them. Each gets the current file name
 * (null for none) and reports a new one, or null to remove it. Files are named relative to the draft store.
 */
class NoteMedia(
    val photo: @Composable (file: String?, onFile: (String?) -> Unit, modifier: Modifier) -> Unit,
    val voice: @Composable (file: String?, onFile: (String?) -> Unit, modifier: Modifier) -> Unit,
    val place: @Composable (lat: Double?, lng: Double?, onMove: (Double, Double) -> Unit, modifier: Modifier) -> Unit,
) {
    companion object {
        /** Where a platform has no pickers. */
        val None = NoteMedia({ _, _, _ -> }, { _, _, _ -> }, { _, _, _, _ -> })
    }
}
