package app.jar.note

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.jar.JarApp
import app.jar.account.AuthRepository
import java.util.concurrent.TimeUnit

/** Sends the waiting drafts and deletes once there is a network; tries again with backoff if the connection drops mid-run. */
class UploadDraftsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as JarApp
        // Anything still waiting (not started yet, a server error) tries again with backoff, which WorkManager caps at 5 h.
        return if (sendAll(app.backend.auth, DraftUploader(FileDraftStore.at(app), app.backend.notes), app.deletes)) Result.success() else Result.retry()
    }

    companion object {
        /** True when nothing is left to try again. */
        internal suspend fun sendAll(auth: AuthRepository, uploader: DraftUploader, deletes: NoteDeletes): Boolean {
            auth.awaitLoaded()
            // Signed out: it all waits for its owner, and signing in queues this again.
            val me = auth.signedInUserId.value ?: return true
            val deleted = deletes.send() == null
            val left = uploader.uploadAll(me)
            return deleted && !shouldRetry(uploader.stoppedOffline, left)
        }

        fun shouldRetry(stoppedOffline: Boolean, left: Int) = stoppedOffline || left > 0

        const val NAME = "upload-drafts"

        /** Replaces a queued or backed-off run, so a new drop goes as soon as there is a network (a drop is idempotent, so cutting a run short is safe). */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<UploadDraftsWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request)
        }

        /** Someone signed in: their waiting notes go up. Nobody is: nothing goes, and the notes wait on the phone. */
        fun signedIn(context: Context, userId: String?) = if (userId == null) cancel(context) else enqueue(context)

        fun cancel(context: Context) { WorkManager.getInstance(context).cancelUniqueWork(NAME) }
    }
}
