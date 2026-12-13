package app.jar.note

import kotlinx.coroutines.CancellationException

class DraftUploader(private val store: DraftStore, private val notes: NoteRepository) {
    /**
     * Uploads each draft's media, then drops the note. A draft and its files go only after the server
     * confirms. Returns how many drafts are still waiting to upload; ones the server refused for good
     * are kept and marked [NoteDraft.failed] for the UI, and are not counted.
     */
    suspend fun uploadAll(): Int {
        var left = 0
        val todo = store.all().filter { it.failed == null }
        for ((i, d) in todo.withIndex()) {
            val result = try {
                val uid = notes.userId()
                val photo = d.photoFile?.let { "$uid/${d.id}/photo.jpg".also { p -> notes.uploadMedia(p, "photos", store.readFile(it)) } }
                val voice = d.voiceFile?.let { "$uid/${d.id}/voice.m4a".also { p -> notes.uploadMedia(p, "voice", store.readFile(it)) } }
                notes.drop(d, photo, voice)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return todo.size - i // network trouble: stop, the rest wait for the next try
            }
            when (result) {
                DropResult.Dropped, DropResult.AlreadyDropped -> store.remove(d.id)
                DropResult.Invalid, DropResult.NotMember -> store.save(d.copy(failed = result))
                DropResult.NotStarted -> left++ // waits until notes open
            }
        }
        return left
    }
}
