package app.jar.remind

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.jar.JarApp
import app.jar.jar.JarRepository
import app.jar.jar.isOpened
import app.jar.jar.memoriesInside
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant

enum class OpeningNews { Opened, NotYet, Nothing }

/** Whether there is anything to say: a jar with memories I can read has opened this week, or is about to as soon as the server's clock gets there. */
suspend fun openingNews(now: Instant, signedIn: suspend () -> Boolean, jars: JarRepository): OpeningNews {
    if (!signedIn()) return OpeningNews.Nothing
    val mine = jars.mine()
    return when {
        mine.any { it.isOpened(now) } -> OpeningNews.Opened
        mine.any { it.nextOpening <= now && it.memoriesInside(now) > 0 } -> OpeningNews.NotYet
        else -> OpeningNews.Nothing
    }
}

/** On opening day, says once that the jars are open, then waits for next year's. */
class OpeningWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val now = clock.now()
        val news = try {
            val backend = (applicationContext as JarApp).backend
            openingNews(now, { backend.auth.awaitLoaded(); backend.auth.signedInUserId.value != null }, backend.jars)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            OpeningNews.NotYet
        }
        // Waits longer each time; after these tries (about a day) the app itself is the news.
        if (news == OpeningNews.NotYet && runAttemptCount < TRIES) return Result.retry()
        if (news == OpeningNews.Opened) ReminderNotifier.opened(applicationContext)
        ReminderScheduler.opening(applicationContext, now, after = true)
        return Result.success()
    }

    companion object {
        /** Tests move the clock. */
        @JvmField var clock: Clock = Clock.System
        private const val TRIES = 11
    }
}
