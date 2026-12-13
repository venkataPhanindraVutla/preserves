package app.jar.remind

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import app.jar.JarApp
import app.jar.jar.Jar
import app.jar.jar.JarRepository
import app.jar.seal.Openings
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalTime
import kotlin.time.Clock

/** Jars of [circleId] (the duo jars when null) that have no note from me this week. */
suspend fun unfilledJars(jars: JarRepository, circleId: String?): List<Jar> =
    (if (circleId == null) jars.duos() else jars.jars(circleId)).filter { !jars.summary(it.id).droppedThisWeek }

/** Posts the unfilled-jar reminders for one slot and queues the next week's run. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val slot = Slot(
            inputData.getString(NAME)!!, inputData.getString(CIRCLE),
            inputData.getInt(WEEKDAY, 7), LocalTime.fromSecondOfDay(inputData.getInt(SECOND, 0)),
        )
        val now = Clock.System.now()
        // Queue the next run first, so a crash or a failure below never ends the weekly habit.
        ReminderScheduler.enqueueNext(applicationContext, slot, now)
        // Notes are not accepted yet.
        if (now < Openings.start) return Result.success()
        val backend = (applicationContext as JarApp).backend
        backend.auth.awaitLoaded()
        try {
            unfilledJars(backend.jars, slot.circleId).forEach { ReminderNotifier.jarWaiting(applicationContext, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline or the server is down: one generic nudge, no retry.
            ReminderNotifier.generic(applicationContext)
        }
        return Result.success()
    }

    companion object {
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
