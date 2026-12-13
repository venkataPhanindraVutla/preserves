package app.jar.note

import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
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
