package app.jar.note

import app.jar.FakeDrafts
import app.jar.account.Msg
import app.jar.jar.Jar
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

private class RecordingNotes(var failWith: Exception? = null) : NoteRepository {
    val uploads = mutableListOf<String>()
    var updated: EditableNote? = null
    override suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray) { failWith?.let { throw it }; uploads += "$bucket/$path" }
    override suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?) = DropResult.Dropped
    override suspend fun editable(jarId: String) = emptyList<EditableNote>()
    override suspend fun update(n: EditableNote) { failWith?.let { throw it }; updated = n }
    override suspend fun delete(id: String) {}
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
