package app.jar.remind

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import app.jar.JarApp
import app.jar.PrefsStore
import app.jar.jar.Jar
import app.jar.jar.JarRepository
import app.jar.seal.Openings
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalTime
import kotlin.time.Clock
import kotlin.time.Instant

/** Jars of [circleId] (the duo and personal jars when null) that are waiting for a note from me: the same list and rule as Home. */
suspend fun unfilledJars(jars: JarRepository, circleId: String?): List<Jar> =
    jars.mine().filter { it.circleId == circleId && !it.myDropped }.map { it.toJar() }

/** Everything one run decides, apart from the queueing of the next run. */
suspend fun remindOnce(
    slot: Slot, now: Instant, muted: Set<String>, signedIn: suspend () -> Boolean,
    jars: JarRepository, post: (Jar) -> Unit, generic: () -> Unit,
) {
    // Muted, notes not accepted yet, or nobody signed in: nothing to say.
    if (slot.circleId in muted || now < Openings.start || !signedIn()) return
    try { unfilledJars(jars, slot.circleId).forEach(post) } catch (e: CancellationException) { throw e } catch (_: Exception) { generic() }
}

/** Posts the unfilled-jar reminders for one slot and queues the next week's run. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val slot = try {
            Slot(
                inputData.getString(NAME)!!, inputData.getString(CIRCLE),
                inputData.getInt(WEEKDAY, 7), LocalTime.fromSecondOfDay(inputData.getInt(SECOND, 0)),
            )
        } catch (_: Exception) { return Result.success() }
        val now = clock.now()
        val muted = try { MutedCircles(PrefsStore(applicationContext)).ids() } catch (_: Exception) { emptySet() }
        // Muted while this run was queued: end the chain; unmuting queues it again.
        if (slot.circleId in muted) return Result.success()
        // Queue the next run first, and always end in success: a failed run would fail its appended successor too.
        try { ReminderScheduler.enqueueNext(applicationContext, slot, now) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        try {
            val backend = (applicationContext as JarApp).backend
            remindOnce(
                slot, now, muted,
                signedIn = { backend.auth.awaitLoaded(); backend.auth.signedInUserId.value != null },
                jars = backend.jars,
                post = { ReminderNotifier.jarWaiting(applicationContext, it) },
                generic = { ReminderNotifier.generic(applicationContext) },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The backend or the session would not load: one generic nudge.
            runCatching { ReminderNotifier.generic(applicationContext) }
        }
        return Result.success()
    }

    companion object {
        /** Tests move the clock. */
        @JvmField var clock: Clock = Clock.System
        private const val NAME = "name"
        private const val CIRCLE = "circle"
        private const val WEEKDAY = "weekday"
        private const val SECOND = "second"

        fun input(slot: Slot): Data = Data.Builder()
            .putString(NAME, slot.name).putString(CIRCLE, slot.circleId)
            .putInt(WEEKDAY, slot.weekday).putInt(SECOND, slot.time.toSecondOfDay())
            .build()
    }
}
