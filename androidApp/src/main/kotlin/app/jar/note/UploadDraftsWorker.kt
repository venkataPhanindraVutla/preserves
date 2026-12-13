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
import java.util.concurrent.TimeUnit

/** Sends the waiting drafts once there is a network; tries again with backoff if the connection drops mid-run. */
class UploadDraftsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val backend = (applicationContext as JarApp).backend
        backend.auth.awaitLoaded()
        val uploader = DraftUploader(FileDraftStore.at(applicationContext), backend.notes)
        // Signed out: the drafts wait for their owner, and signing in queues this again.
        val left = uploader.uploadAll(backend.auth.signedInUserId.value ?: return Result.success())
        // Drafts still waiting (not started yet, a server error) try again with backoff, which WorkManager caps at 5 h.
        return if (shouldRetry(uploader.stoppedOffline, left)) Result.retry() else Result.success()
    }

    companion object {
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

        fun cancel(context: Context) { WorkManager.getInstance(context).cancelUniqueWork(NAME) }
    }
}
