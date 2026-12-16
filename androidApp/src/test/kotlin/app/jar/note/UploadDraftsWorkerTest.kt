package app.jar.note

import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import app.jar.KeptDeletes
import app.jar.NoNotes
import app.jar.OfflineAuth
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UploadDraftsWorkerTest {
    @Test
    fun leftDraftsRetry() {
        assertTrue(UploadDraftsWorker.shouldRetry(stoppedOffline = false, left = 2))
        assertTrue(UploadDraftsWorker.shouldRetry(stoppedOffline = true, left = 0))
        assertFalse(UploadDraftsWorker.shouldRetry(stoppedOffline = false, left = 0))
    }

    @Test
    fun theWorkerSendsWaitingDeletesAsTheirOwnerAndTriesAgainWhileOneWaits() = runBlocking {
        val auth = OfflineAuth(); val drafts = KeptDeletes(); var up = false; val sent = mutableListOf<String>()
        val notes = object : NoteRepository by NoNotes() { override suspend fun delete(n: EditableNote) { if (!up) throw java.io.IOException("no signal"); sent += n.id } }
        val jar = app.jar.jar.Jar("j1", null, JarKind.Beauty, Visibility.Private)
        for ((id, who) in listOf("n1" to "u1", "hers" to "u2")) drafts.saveDelete(NoteDelete(EditableNote(id, "j1", kotlin.time.Clock.System.now()), jar, who))
        suspend fun run() = UploadDraftsWorker.sendAll(auth, DraftUploader(drafts, notes), NoteDeletes(drafts, notes, { auth.signedInUserId.value }))
        assertFalse(run()); up = true
        auth.signedInUserId.value = null; assertTrue(run()); assertEquals(emptyList(), sent)
        auth.signedInUserId.value = "u1"; assertTrue(run())
        assertEquals(listOf("n1"), sent); assertEquals(listOf("hers"), drafts.waiting.keys.toList())
    }

    @Test
    fun signingOutCancelsTheUploadAndSigningInQueuesItAgain() {
        val context: Context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        fun live() = WorkManager.getInstance(context).getWorkInfosForUniqueWork(UploadDraftsWorker.NAME).get().count { it.state == WorkInfo.State.ENQUEUED }
        UploadDraftsWorker.signedIn(context, "u1"); assertEquals(1, live())
        UploadDraftsWorker.signedIn(context, null); assertEquals(0, live())
        UploadDraftsWorker.signedIn(context, "u1"); assertEquals(1, live())
    }

    // A new drop replaces a queued (maybe backed-off) run instead of waiting behind it.
    @Test
    fun newDropDoesNotWaitBehindAQueuedRun() {
        val context: Context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        UploadDraftsWorker.enqueue(context)
        UploadDraftsWorker.enqueue(context)
        val live = WorkManager.getInstance(context).getWorkInfosForUniqueWork(UploadDraftsWorker.NAME).get().filter { it.state != WorkInfo.State.CANCELLED }
        assertEquals(listOf(WorkInfo.State.ENQUEUED), live.map { it.state })
    }
}
