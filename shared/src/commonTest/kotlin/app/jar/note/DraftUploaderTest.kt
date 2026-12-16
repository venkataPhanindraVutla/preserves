package app.jar.note

import app.jar.account.Msg
import io.github.jan.supabase.auth.exception.TokenExpiredException
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private class FakeStore(drafts: List<NoteDraft>, val files: MutableMap<String, ByteArray> = mutableMapOf(), val unreadable: Set<String> = emptySet()) : DraftStore {
    val drafts = drafts.associateBy { it.id }.toMutableMap()
    override suspend fun save(d: NoteDraft) { drafts[d.id] = d }
    override suspend fun all() = drafts.values.toList()
    override suspend fun remove(id: String) {
        drafts.remove(id)?.let { d -> listOfNotNull(d.photoFile, d.voiceFile).forEach { files.remove(it) } }
    }
    override suspend fun readFile(name: String): ByteArray {
        if (name in unreadable) throw IOException("gone")
        return files.getValue(name)
    }
    override suspend fun saveDelete(d: NoteDelete) {}
    override suspend fun deletes() = emptyList<NoteDelete>()
    override suspend fun removeDelete(id: String) {}
    override suspend fun clear() { drafts.clear(); files.clear() }
}

private class FakeNotes(private val onUpload: () -> Unit = {}, private val onDrop: (Int, NoteDraft) -> DropResult) : NoteRepository {
    val dropped = mutableListOf<String>()
    val uploads = mutableListOf<String>()
    val photoPaths = mutableListOf<String?>()
    override suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray) { onUpload(); uploads += "$bucket/$path" }
    override suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?): DropResult {
        dropped += d.id
        photoPaths += photoPath
        return onDrop(dropped.size, d)
    }
    override suspend fun editable(jarId: String) = emptyList<EditableNote>()
    val updates = mutableListOf<EditableNote>()
    var sealed = false
    override suspend fun update(n: EditableNote): Boolean { updates += n; return !sealed }
    override suspend fun delete(n: EditableNote) {}
    override suspend fun removeMedia(bucket: String, path: String) {}
    override suspend fun opened(jarId: String, openedAt: Instant) = emptyList<OpenedNote>()
    override suspend fun media(bucket: String, path: String) = ByteArray(0)
    override fun userId() = "u1"
}

private fun draft(id: String, photo: String? = null) =
    NoteDraft(id, "j1", JarKind.Beauty, Instant.parse("2027-01-02T03:04:05Z"), body = "hi", photoFile = photo)

class DraftUploaderTest {
    @AfterTest fun closeIt() { OpenDraft.id = null }

    /** The old words never go while the person is changing them. */
    @Test
    fun theOneOpenInTheComposerWaits() = runTest {
        val store = FakeStore(listOf(draft("a"), draft("b")))
        val notes = FakeNotes { _, _ -> DropResult.Dropped }
        OpenDraft.id = "a"
        assertEquals(1, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(listOf("b"), notes.dropped); assertEquals(setOf("a"), store.drafts.keys)
        OpenDraft.id = null
        assertEquals(0, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(listOf("b", "a"), notes.dropped)
    }

    /** The server took the first try but its answer was lost, and the words were changed here since. */
    @Test
    fun aChangeToOneTheServerAlreadyHasIsMadeThere() = runTest {
        val store = FakeStore(listOf(draft("a", photo = "a/gone.jpg").copy(body = "new words", edited = true)))
        val notes = FakeNotes { _, _ -> DropResult.AlreadyDropped }
        assertEquals(0, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(listOf("new words" to "u1/a/photo.jpg"), notes.updates.map { it.body to it.photoPath })
        assertTrue(store.drafts.isEmpty())
    }

    @Test
    fun aChangeThatCameTooLateIsKeptToCopy() = runTest {
        val store = FakeStore(listOf(draft("a").copy(body = "new words", edited = true)))
        val notes = FakeNotes { _, _ -> DropResult.AlreadyDropped }.apply { sealed = true }
        DraftUploader(store, notes).uploadAll("u1")
        assertEquals("new words" to DropResult.Invalid, store.drafts.getValue("a").let { it.body to it.failed })
    }

    /** Its photo and voice are still needed by the person changing it. */
    @Test
    fun oneOpenedWhileItWasOnItsWayStaysOnThePhone() = runTest {
        val store = FakeStore(listOf(draft("a", photo = "a/photo.jpg")), mutableMapOf("a/photo.jpg" to ByteArray(1)))
        val notes = FakeNotes { _, _ -> OpenDraft.id = "a"; DropResult.Dropped }
        assertEquals(1, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(setOf("a"), store.drafts.keys); assertEquals(setOf("a/photo.jpg"), store.files.keys)
    }

    @Test
    fun aChangeKeptWhileTheOldWordsWereOnTheirWayGoesNext() = runTest {
        val store = FakeStore(listOf(draft("a")))
        val notes = FakeNotes { n, d -> if (n == 1) { store.drafts["a"] = d.copy(body = "new words", edited = true); DropResult.Dropped } else DropResult.AlreadyDropped }
        assertEquals(1, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(0, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(listOf<String?>("new words"), notes.updates.map { it.body })
    }

    @Test
    fun retryAfterTimeoutMakesOneNote() = runTest {
        val store = FakeStore(listOf(draft("a")))
        val notes = FakeNotes { n, _ -> if (n == 1) throw IOException("timeout") else DropResult.AlreadyDropped }
        val up = DraftUploader(store, notes)
        assertEquals(1, up.uploadAll("u1"))
        assertEquals(1, store.drafts.size)
        assertEquals(0, up.uploadAll("u1"))
        assertTrue(store.drafts.isEmpty())
        assertEquals(listOf("a", "a"), notes.dropped)
    }

    @Test
    fun aDraftRemovedWhileItsPhotoUploadsIsNotDropped() = runTest {
        // Its note was deleted meanwhile: dropping the old copy would put it back in the jar.
        val store = FakeStore(listOf(draft("a", photo = "p"), draft("b")), mutableMapOf("p" to ByteArray(1)))
        val notes = FakeNotes(onUpload = { store.drafts.remove("a") }) { _, _ -> DropResult.Dropped }
        assertEquals(0, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(listOf("b"), notes.dropped)
    }

    @Test
    fun aTokenThatRanOutOfflineIsNoSignal() = assertEquals(Msg.NO_SIGNAL, TokenExpiredException().failure().msg)

    @Test
    fun saysWhenItStoppedOffline() = runTest {
        val offline = DraftUploader(FakeStore(listOf(draft("a"))), FakeNotes { _, _ -> throw IOException("offline") })
        offline.uploadAll("u1")
        assertTrue(offline.stoppedOffline)
        val other = DraftUploader(FakeStore(listOf(draft("a"))), FakeNotes { _, _ -> throw IllegalStateException("bad") })
        other.uploadAll("u1")
        assertTrue(!other.stoppedOffline)
    }

    @Test
    fun partialFailureKeepsRemainingDrafts() = runTest {
        val store = FakeStore(listOf(draft("a"), draft("b"), draft("c")))
        val notes = FakeNotes { n, _ -> if (n == 2) throw IOException("offline") else DropResult.Dropped }
        assertEquals(2, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(setOf("b", "c"), store.drafts.keys)
        assertEquals(listOf("a", "b"), notes.dropped)
    }

    @Test
    fun filesDeletedOnlyAfterConfirm() = runTest {
        val store = FakeStore(listOf(draft("a", "a.jpg")), mutableMapOf("a.jpg" to byteArrayOf(1)))
        val notes = FakeNotes { _, _ -> throw IOException("timeout") }
        DraftUploader(store, notes).uploadAll("u1")
        assertEquals(listOf("photos/u1/a/photo.jpg"), notes.uploads)
        assertTrue("a.jpg" in store.files)
        assertTrue("a" in store.drafts)
    }

    @Test
    fun confirmedDropRemovesFiles() = runTest {
        val store = FakeStore(listOf(draft("a", "a.jpg")), mutableMapOf("a.jpg" to byteArrayOf(1)))
        DraftUploader(store, FakeNotes { _, _ -> DropResult.Dropped }).uploadAll("u1")
        assertTrue(store.files.isEmpty())
    }

    @Test
    fun invalidIsKeptAndMarked() = runTest {
        val store = FakeStore(listOf(draft("a", "a.jpg")), mutableMapOf("a.jpg" to byteArrayOf(1)))
        val notes = FakeNotes { _, _ -> DropResult.Invalid }
        val up = DraftUploader(store, notes)
        assertEquals(0, up.uploadAll("u1"))
        assertEquals(DropResult.Invalid, assertNotNull(store.drafts["a"]).failed)
        assertTrue("a.jpg" in store.files)
        up.uploadAll("u1")
        assertEquals(1, notes.dropped.size, "a failed draft is not retried")
    }

    @Test
    fun mediaRefusedStillDrops() = runTest {
        val store = FakeStore(listOf(draft("a", "a.jpg")), mutableMapOf("a.jpg" to byteArrayOf(1)))
        val notes = FakeNotes(onUpload = { throw IllegalStateException("403") }) { _, _ -> DropResult.AlreadyDropped }
        assertEquals(0, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(listOf("a"), notes.dropped)
        assertTrue(store.drafts.isEmpty())
    }

    @Test
    fun nonNetworkErrorDoesNotBlockQueue() = runTest {
        val store = FakeStore(listOf(draft("a"), draft("b")))
        val notes = FakeNotes { n, _ -> if (n == 1) throw IllegalStateException("odd") else DropResult.Dropped }
        assertEquals(1, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(setOf("a"), store.drafts.keys)
        assertEquals(listOf("a", "b"), notes.dropped)
    }

    @Test
    fun notMemberIsKeptAndMarked() = runTest {
        val store = FakeStore(listOf(draft("a")))
        assertEquals(0, DraftUploader(store, FakeNotes { _, _ -> DropResult.NotMember }).uploadAll("u1"))
        assertEquals(DropResult.NotMember, assertNotNull(store.drafts["a"]).failed)
    }

    @Test
    fun notStartedIsKeptUnmarkedAndCounted() = runTest {
        val store = FakeStore(listOf(draft("a")))
        assertEquals(1, DraftUploader(store, FakeNotes { _, _ -> DropResult.NotStarted }).uploadAll("u1"))
        assertEquals(null, assertNotNull(store.drafts["a"]).failed)
    }

    @Test
    fun refusedMediaOnFirstDropKeepsDraftForRetry() = runTest {
        val store = FakeStore(listOf(draft("a", "a.jpg")), mutableMapOf("a.jpg" to byteArrayOf(1)))
        val notes = FakeNotes(onUpload = { throw IllegalStateException("403") }) { _, _ -> DropResult.Dropped }
        assertEquals(1, DraftUploader(store, notes).uploadAll("u1"))
        assertTrue("a" in store.drafts)
        assertTrue("a.jpg" in store.files)
        assertEquals(null, store.drafts["a"]!!.failed)
    }

    @Test
    fun missingLocalFileDropsWithoutIt() = runTest {
        val store = FakeStore(listOf(draft("a", "a.jpg"), draft("b")), mutableMapOf("a.jpg" to byteArrayOf(1)), unreadable = setOf("a.jpg"))
        val notes = FakeNotes { _, _ -> DropResult.Dropped }
        assertEquals(0, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(listOf("a", "b"), notes.dropped)
        assertEquals(listOf<String?>(null, null), notes.photoPaths)
        assertTrue(store.drafts.isEmpty())
    }

    @Test
    fun otherUsersDraftNotUploaded() = runTest {
        val theirs = draft("a").copy(authorId = "u2")
        val store = FakeStore(listOf(theirs, draft("b").copy(authorId = "u1")))
        val notes = FakeNotes { _, _ -> DropResult.Dropped }
        assertEquals(0, DraftUploader(store, notes).uploadAll("u1"))
        assertEquals(listOf("b"), notes.dropped)
        assertEquals(theirs, store.drafts["a"], "left waiting for its owner, not failed")
    }
}
