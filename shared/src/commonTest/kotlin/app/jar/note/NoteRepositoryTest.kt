package app.jar.note

import app.jar.FakeClock
import app.jar.MockSupabase
import app.jar.json
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.ktor.http.decodeURLPart
import kotlinx.coroutines.test.runTest
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import io.ktor.client.engine.mock.respond
import kotlin.time.Instant
import kotlinx.io.IOException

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
    fun onlyNotesStillInsideTheirDayAndTheirOpeningAreOffered() = runTest {
        val now = Instant.parse("2027-06-30T14:00:00Z")
        val mock = MockSupabase { _, _ -> json("""[{"id":"n1","jar_id":"j1","created_at":"2027-06-30T13:00:00Z","opens_at":"2027-06-30T14:30:00Z"}]""") }
        mock.client.auth.importSession(UserSession("t", "r", expiresIn = 3600, tokenType = "bearer", user = UserInfo(aud = "a", id = "u1")), autoRefresh = false)
        val note = SupabaseNoteRepository(mock.client, FakeClock(now)).editable("j1").single()
        val url = mock.urls.last().decodeURLPart()
        assertTrue("opens_at=gt.$now" in url && "created_at=gt.${now - 24.hours}" in url, url)
        assertEquals(now + 30.minutes, note.sealsAt, "the jar opens before its day is up")
        assertEquals(note.createdAt + 24.hours, note.copy(opensAt = now + 100.hours).sealsAt)
    }

    @Test
    fun updateOfASealedNoteSaysSo() = runTest {
        val note = EditableNote("n1", "j1", Instant.parse("2027-01-02T03:04:05Z"), body = "x")
        assertFalse(SupabaseNoteRepository(MockSupabase { _, _ -> json("[]") }.client).update(note))
        assertTrue(SupabaseNoteRepository(MockSupabase { _, _ -> json("""[{"id":"n1"}]""") }.client).update(note))
    }

    @Test
    fun deleteRemovesTheRowThenItsMediaEvenWhenAFileFails() = runTest {
        val mock = MockSupabase { path, _ -> if (path == "/rest/v1/notes") json("""[{"id":"n1"}]""") else throw IOException("no signal") }
        SupabaseNoteRepository(mock.client).delete(withFiles) // the note is gone: not a failed delete
        assertEquals(listOf("/rest/v1/notes", "/storage/v1/object/photos", "/storage/v1/object/voice"), mock.calls.map { it.first })
        assertTrue("u1/n1/photo.jpg" in mock.calls[1].second, mock.calls[1].second)
    }

    private val withFiles = EditableNote("n1", "j1", Instant.parse("2027-01-02T03:04:05Z"), photoPath = "u1/n1/photo.jpg", voicePath = "u1/n1/voice.m4a")

    /** A delete that removes no row, [at] hours after the note; the server then shows the note and its jar as told. */
    private suspend fun removesNothing(at: Double, note: Boolean = false, jar: Boolean = true): List<String> {
        var deleted = false
        val mock = MockSupabase { path, _ ->
            json(when { path == "/rest/v1/notes" && !deleted -> "[]".also { deleted = true }; path == "/rest/v1/notes" && note || path == "/rest/v1/jars" && jar -> """[{"id":"x"}]"""; else -> "[]" })
        }
        SupabaseNoteRepository(mock.client, FakeClock(withFiles.createdAt + at.hours)).delete(withFiles)
        return mock.calls.map { it.first }
    }

    @Test
    fun aNoteThatIsGoneAlreadyIsDeleted() = runTest { // an earlier answer was lost
        assertEquals(listOf("/storage/v1/object/photos", "/storage/v1/object/voice"), removesNothing(at = 2.0).takeLast(2))
    }

    @Test
    fun aNoteStillInsideItsTimeHasNotSealed() = runTest {
        assertFailsWith<IllegalStateException> { removesNothing(at = 2.0, note = true) }
    }

    @Test
    fun aDeleteThatCanNoLongerBeDoneSaysSo() = runTest {
        assertFailsWith<NoteSealed> { removesNothing(at = 24.0) }
        assertFailsWith<NoteSealed> { removesNothing(at = 23.95) } // the phone's clock may be a little behind
        assertFailsWith<NoteSealed> { removesNothing(at = 2.0, jar = false) } // out of the jar: it is hidden, not gone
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

    private val rows = """[
        {"id":"n1","author_id":"u1","created_at":"2026-12-20T10:00:00Z","body":"hi","opens_at":"2026-12-31T14:30:00Z"},
        {"id":"n2","author_id":"gone","created_at":"2026-12-21T10:00:00Z","photo_path":"gone/n2/photo.jpg"},
        {"id":"n3","author_id":"u1","created_at":"2026-12-22T10:00:00Z","voice_path":"u1/n3/voice.m4a","link_url":"https://x.test","place_name":"Pier"}]"""
    private val openedAt = Instant.parse("2026-12-31T14:30:00Z")

    @Test
    fun openedAsksForTheJarsNotesThenTheAuthorsProfiles() = runTest {
        val mock = MockSupabase { path, _ ->
            if (path == "/rest/v1/notes") json(rows) else json("""[{"id":"u1","display_name":"Asha","avatar":"x"}]""")
        }
        val got = SupabaseNoteRepository(mock.client).opened("j1", openedAt)
        assertEquals(listOf("/rest/v1/notes", "/rest/v1/profiles"), mock.calls.map { it.first })
        val notesUrl = mock.urls[0]
        assertTrue("jar_id=eq.j1" in notesUrl && "opens_at=eq.2026-12-31T14:30:00Z" in notesUrl.replace("%3A", ":"), notesUrl)
        assertTrue("order=created_at.asc.nullslast,id.asc.nullslast" in notesUrl.replace("%2C", ","), notesUrl)
        val profilesUrl = mock.urls[1].replace("%2C", ",")
        assertTrue("id=in.(u1,gone)" in profilesUrl || "id=in.(u1,gone)" in profilesUrl.replace("%28", "(").replace("%29", ")"), profilesUrl)
        assertEquals(listOf("n1", "n2", "n3"), got.map { it.id })
        assertEquals(listOf("Asha", null, "Asha"), got.map { it.authorName })
        assertEquals("u1/n3/voice.m4a", got[2].voicePath)
        assertEquals("Pier", got[2].placeName)
    }

    @Test
    fun aFailedProfileQueryKeepsTheNotes() = runTest {
        val mock = MockSupabase { path, _ -> if (path == "/rest/v1/notes") json(rows) else json("{}", io.ktor.http.HttpStatusCode.InternalServerError) }
        val got = SupabaseNoteRepository(mock.client).opened("j1", openedAt)
        assertEquals(3, got.size)
        assertEquals(listOf(null, null, null), got.map { it.authorName })
    }

    @Test
    fun aFailedNotesQueryFails() = runTest {
        val mock = MockSupabase { _, _ -> json("{}", io.ktor.http.HttpStatusCode.InternalServerError) }
        assertFailsWith<Exception> { SupabaseNoteRepository(mock.client).opened("j1", openedAt) }
    }

    @Test
    fun noNotesNeedsNoProfileQuery() = runTest {
        val mock = MockSupabase { _, _ -> json("[]") }
        assertEquals(emptyList(), SupabaseNoteRepository(mock.client).opened("j1", openedAt))
        assertEquals(1, mock.calls.size)
    }

    @Test
    fun mediaComesFromTheBucketAsTheSignedInUser() = runTest {
        val mock = MockSupabase { _, _ -> respond(byteArrayOf(1, 2, 3)) }
        assertEquals(listOf<Byte>(1, 2, 3), SupabaseNoteRepository(mock.client).media("photos", "u1/n1/photo.jpg").toList())
        assertTrue(mock.calls.single().first.endsWith("/photos/u1/n1/photo.jpg"), mock.calls.single().first)
        assertTrue("/authenticated/" in mock.calls.single().first)
    }
}
