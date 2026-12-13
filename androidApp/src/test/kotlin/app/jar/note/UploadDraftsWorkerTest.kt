package app.jar.note

import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UploadDraftsWorkerTest {
    @Test
    fun leftDraftsRetry() {
        assertTrue(UploadDraftsWorker.shouldRetry(stoppedOffline = false, left = 2))
        assertTrue(UploadDraftsWorker.shouldRetry(stoppedOffline = true, left = 0))
        assertFalse(UploadDraftsWorker.shouldRetry(stoppedOffline = false, left = 0))
    }
}
