package app.jar.note

import app.jar.MockSupabase
import app.jar.json
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class NoteRepositoryTest {
    @Test
    fun dropSendsWrittenAt() = runTest {
        val mock = MockSupabase { _, _ -> json("\"dropped\"") }
        val d = NoteDraft("n1", "j1", JarKind.Beauty, Instant.parse("2027-01-02T03:04:05Z"), body = "hi", photoFile = "p.jpg")
        val r = SupabaseNoteRepository(mock.client).drop(d, "u/n1/photo.jpg", null)
        assertEquals(DropResult.Dropped, r)
        val (path, body) = mock.calls.single()
        assertEquals("/rest/v1/rpc/drop_note", path)
        assertTrue("\"p_written_at\":\"2027-01-02T03:04:05Z\"" in body, body)
        assertTrue("\"p_photo_path\":\"u/n1/photo.jpg\"" in body, body)
        assertTrue("\"p_voice_path\":null" in body, body)
        assertTrue("photoFile" !in body && "\"failed\"" !in body, "draft json must not leak")
    }

    @Test
    fun dropMapsResults() = runTest {
        val cases = mapOf(
            "already_dropped" to DropResult.AlreadyDropped, "not_member" to DropResult.NotMember,
            "not_started" to DropResult.NotStarted, "invalid" to DropResult.Invalid,
        )
        val d = NoteDraft("n1", "j1", JarKind.Worries, Instant.parse("2027-01-02T03:04:05Z"), body = "x")
        for ((wire, expected) in cases) {
            val mock = MockSupabase { _, _ -> json("\"$wire\"") }
            assertEquals(expected, SupabaseNoteRepository(mock.client).drop(d, null, null))
        }
    }
}
