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
        val left = uploader.uploadAll()
        // Drafts still waiting (not started yet, a server error) try again with backoff, which WorkManager caps at 5 h.
        return if (shouldRetry(uploader.stoppedOffline, left)) Result.retry() else Result.success()
    }

    companion object {
        fun shouldRetry(stoppedOffline: Boolean, left: Int) = stoppedOffline || left > 0

        const val NAME = "upload-drafts"

        /** Appends, so a save made during a run is picked up by the next one. */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<UploadDraftsWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
