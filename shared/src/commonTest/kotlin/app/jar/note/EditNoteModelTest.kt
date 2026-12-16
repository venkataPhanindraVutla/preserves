package app.jar.note

import app.jar.FakeClock
import app.jar.FakeDrafts
import app.jar.MockSupabase
import app.jar.account.Msg
import app.jar.jar.Jar
import app.jar.json
import io.ktor.http.HttpStatusCode
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

private class RecordingNotes(var failWith: Exception? = null, val sealed: Boolean = false) : NoteRepository {
    val uploads = mutableListOf<String>()
    val log = mutableListOf<String>()
    var updated: EditableNote? = null
    override suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray) { failWith?.let { throw it }; uploads += "$bucket/$path" }
    override suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?) = DropResult.Dropped
    override suspend fun editable(jarId: String) = emptyList<EditableNote>()
    override suspend fun update(n: EditableNote): Boolean { failWith?.let { throw it }; if (sealed) return false; updated = n; log += "update"; return true }
    override suspend fun delete(n: EditableNote) {}
    override suspend fun removeMedia(bucket: String, path: String) { log += "remove $bucket/$path" }
    override suspend fun opened(jarId: String, openedAt: Instant) = emptyList<OpenedNote>()
    override suspend fun media(bucket: String, path: String) = ByteArray(0)
    override fun userId() = "u1"
}

class EditNoteModelTest {
    private val jar = Jar("j1", "c1", JarKind.Beauty, Visibility.Private)
    private val note = EditableNote("n1", "j1", Instant.fromEpochSeconds(100), body = "old", photoPath = "u1/n1/photo.jpg")

    @Test
    fun unchangedPhotoIsNotUploadedAgain() = runTest {
        val notes = RecordingNotes()
        val m = EditNoteModel(jar, note, FakeDrafts(), notes)
        m.setBody("new")
        assertTrue(m.submit())
        assertTrue(notes.uploads.isEmpty())
        assertEquals("new", notes.updated?.body)
        assertEquals("u1/n1/photo.jpg", notes.updated?.photoPath)
    }

    @Test
    fun replacedPhotoGoesToTheSamePath() = runTest {
        val notes = RecordingNotes()
        val m = EditNoteModel(jar, note, FakeDrafts(), notes)
        m.attachPhoto("edit-n1/photo.jpg")
        assertTrue(m.submit())
        assertEquals(listOf("photos/u1/n1/photo.jpg"), notes.uploads)
        assertEquals("u1/n1/photo.jpg", notes.updated?.photoPath)
    }

    @Test
    fun sealedNoteSaysSo() = runTest {
        val m = EditNoteModel(jar, note, FakeDrafts(), RecordingNotes(sealed = true))
        m.setBody("new")
        assertFalse(m.submit())
        assertEquals(Msg.NOTE_SEALED, m.state.value.error?.msg)
    }

    @Test
    fun aRemovedPhotoIsDeletedOnlyOnceTheNoteIsSaved() = runTest {
        val notes = RecordingNotes()
        val m = EditNoteModel(jar, note, FakeDrafts(), notes)
        m.attachPhoto(null)
        assertTrue(m.submit())
        assertEquals(listOf("update", "remove photos/u1/n1/photo.jpg"), notes.log)
        assertEquals(null, notes.updated?.photoPath)
    }

    @Test
    fun aRemovedPhotoIsStillThereWhenTheJarOpenedWhileTheSheetWasUp() = runTest {
        val notes = RecordingNotes(sealed = true)
        val m = EditNoteModel(jar, note, FakeDrafts(), notes)
        m.attachPhoto(null)
        assertFalse(m.submit())
        assertEquals(emptyList(), notes.log)
        assertEquals(Msg.NOTE_SEALED, m.state.value.error?.msg)
    }

    @Test
    fun aFileThatCannotBeDeletedDoesNotSpoilTheSave() = runTest {
        val notes = object : NoteRepository by RecordingNotes() { override suspend fun removeMedia(bucket: String, path: String) = throw IOException("offline") }
        val m = EditNoteModel(jar, note, FakeDrafts(), notes)
        m.attachPhoto(null)
        assertTrue(m.submit())
        assertEquals(null, m.state.value.error)
    }

    /** What is said when storage answers a new photo with [status] and [message], [age] after the note was written. */
    private suspend fun refusedPhoto(status: HttpStatusCode, message: String, age: Duration): Msg? {
        val mock = MockSupabase { _, _ -> json("""{"statusCode":"${status.value}","error":"Refused","message":"$message"}""", status) }
        val notes = object : NoteRepository by SupabaseNoteRepository(mock.client) { override fun userId() = "u1" }
        val picked = object : DraftStore by FakeDrafts() { override suspend fun readFile(name: String) = byteArrayOf(1) }
        val m = EditNoteModel(jar, note, picked, notes, FakeClock(note.createdAt + age))
        m.attachPhoto("edit-n1/photo.jpg")
        assertFalse(m.submit())
        assertEquals(1, mock.calls.size, "the note itself is left alone")
        return m.state.value.error?.msg
    }

    @Test
    fun aNewPhotoForASealedNoteSaysItSealed() = runTest {
        for (status in listOf(HttpStatusCode.BadRequest, HttpStatusCode.Forbidden)) {
            assertEquals(Msg.NOTE_SEALED, refusedPhoto(status, "new row violates row-level security policy", 1.hours)) // this phone's clock may be behind
            assertEquals(Msg.NOTE_SEALED, refusedPhoto(status, "anything", 24.hours))
        }
    }

    @Test
    fun aPhotoRefusedForAnotherReasonDoesNotSayItSealed() = runTest {
        assertEquals(Msg.SOMETHING_WRONG, refusedPhoto(HttpStatusCode.BadRequest, "mime type image/heic is not supported", 1.hours))
    }

    @Test
    fun networkFailureSaysNoSignalAndKeepsTheSheet() = runTest {
        val m = EditNoteModel(jar, note, FakeDrafts(), RecordingNotes(IOException("offline")))
        m.setBody("new")
        assertFalse(m.submit())
        assertEquals(Msg.NO_SIGNAL, m.state.value.error?.msg)
        assertFalse(m.state.value.saving)
    }

    @Test
    fun emptiedNoteIsRefused() = runTest {
        val m = EditNoteModel(jar, note.copy(photoPath = null), FakeDrafts(), RecordingNotes())
        m.setBody("")
        assertFalse(m.submit())
        assertEquals(DraftProblem.Empty, m.state.value.problem)
    }
}
