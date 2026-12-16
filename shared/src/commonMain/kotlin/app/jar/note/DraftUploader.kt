package app.jar.note

import app.jar.account.Msg
import app.jar.account.Notice
import io.github.jan.supabase.auth.exception.TokenExpiredException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException

/** No signal (or a token that ran out without one), rather than an answer from the server: worth stopping an upload for, since every other draft would fail the same way. */
internal fun Throwable.isNetwork() = this is IOException || this is HttpRequestException || this is HttpRequestTimeoutException || this is TokenExpiredException

/** What to say when a request failed: no signal only when that is why. */
internal fun Throwable.failure() = Notice(if (isNetwork()) Msg.NO_SIGNAL else Msg.SOMETHING_WRONG)

class DraftUploader(private val store: DraftStore, private val notes: NoteRepository) {
    /** True when the last run stopped on a connectivity error, so a caller knows to try again later. */
    var stoppedOffline = false
        private set

    /**
     * Uploads each draft's media, then drops the note. A draft and its files go only after the server
     * confirms. Returns how many drafts are still waiting; ones the server refused for good are kept and
     * marked [NoteDraft.failed] for the UI, and are not counted. A network error stops the run; any other
     * error leaves that one draft in place and moves on, so one bad draft never blocks the queue. Only [me]'s drafts
     * go; another account's wait, uncounted, for that account to sign in again.
     */
    suspend fun uploadAll(me: String): Int {
        var left = 0
        stoppedOffline = false
        val todo = store.mine(me).filter { it.failed == null }
        for ((i, d) in todo.withIndex()) {
            if (d.id == OpenDraft.id) { left++; continue }
            var refused = false
            val result = try {
                // A missing file is gone for good: drop without it. A refused upload still goes on to drop, which may
                // already know the note; if it doesn't, the draft stays so the next run can upload again.
                suspend fun upload(file: String?, bucket: String, name: String): String? {
                    val bytes = file?.let { runCatching { store.readFile(it) }.getOrNull() } ?: return null
                    val path = "$me/${d.id}/$name"
                    try {
                        notes.uploadMedia(path, bucket, bytes)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (e.isNetwork()) throw e
                        refused = true
                    }
                    return path
                }
                val photo = upload(d.photoFile, "photos", "photo.jpg")
                val voice = upload(d.voiceFile, "voice", "voice.m4a")
                // Gone while its media uploaded: its note was deleted, and this old copy would put it back.
                if (store.all().none { it.id == d.id }) continue
                if (d.id == OpenDraft.id) { left++; continue }
                val r = notes.drop(d, photo, voice)
                // There already, perhaps with the words from before they were changed here.
                if (r == DropResult.AlreadyDropped && d.edited && !change(me, d)) DropResult.Invalid else r
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e.isNetwork()) { stoppedOffline = true; return todo.size - i }
                left++
                continue
            }
            // Changed, or opened to be changed, while it was on its way: what is here then goes next time.
            if (d.id == OpenDraft.id || store.all().any { it.id == d.id && it != d }) { left++; continue }
            when (result) {
                DropResult.AlreadyDropped -> store.remove(d.id)
                DropResult.Dropped -> if (refused) left++ else store.remove(d.id)
                DropResult.Invalid, DropResult.NotMember -> store.save(d.copy(failed = result))
                DropResult.NotStarted -> left++ // waits until notes open
            }
        }
        return left
    }

    /** False when it has sealed there meanwhile. A file that is not on the phone any more went up with the first try. */
    private suspend fun change(me: String, d: NoteDraft) = notes.update(
        EditableNote(
            d.id, d.jarId, d.writtenAt, d.body.ifBlank { null }, d.linkUrl, d.placeName, d.lat, d.lng,
            d.photoFile?.let { "$me/${d.id}/photo.jpg" }, d.voiceFile?.let { "$me/${d.id}/voice.m4a" },
        ),
    )
}
