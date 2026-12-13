package app.jar.note

import io.github.jan.supabase.exceptions.HttpRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException

/** Connectivity trouble: worth stopping for, since every other draft would fail the same way. */
private fun Throwable.isNetwork() = this is IOException || this is HttpRequestException || this is HttpRequestTimeoutException

class DraftUploader(private val store: DraftStore, private val notes: NoteRepository) {
    /**
     * Uploads each draft's media, then drops the note. A draft and its files go only after the server
     * confirms. Returns how many drafts are still waiting; ones the server refused for good are kept and
     * marked [NoteDraft.failed] for the UI, and are not counted. A network error stops the run; any other
     * error leaves that one draft in place and moves on, so one bad draft never blocks the queue.
     */
    suspend fun uploadAll(): Int {
        var left = 0
        val todo = store.all().filter { it.failed == null }
        for ((i, d) in todo.withIndex()) {
            val result = try {
                val uid = notes.userId()
                // A refused upload (e.g. past the 24 h write window) still goes on to drop, which may already know the note.
                val photo = d.photoFile?.let { upload(uid, d, it, "photos", "photo.jpg") }
                val voice = d.voiceFile?.let { upload(uid, d, it, "voice", "voice.m4a") }
                notes.drop(d, photo, voice)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e.isNetwork()) return todo.size - i
                left++
                continue
            }
            when (result) {
                DropResult.Dropped, DropResult.AlreadyDropped -> store.remove(d.id)
                DropResult.Invalid, DropResult.NotMember -> store.save(d.copy(failed = result))
                DropResult.NotStarted -> left++ // waits until notes open
            }
        }
        return left
    }

    private suspend fun upload(uid: String, d: NoteDraft, file: String, bucket: String, name: String): String {
        val path = "$uid/${d.id}/$name"
        try {
            notes.uploadMedia(path, bucket, store.readFile(file))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.isNetwork()) throw e
        }
        return path
    }
}
