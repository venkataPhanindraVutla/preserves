package app.jar.remind

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import app.jar.circle.Circle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalTime
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Instant

/** One weekly reminder: a circle's (or the duos' and personal jars', [circleId] null) weekday (1=Mon..7=Sun) and time, in Kolkata. */
data class Slot(val name: String, val circleId: String?, val weekday: Int, val time: LocalTime)

object ReminderScheduler {
    const val TAG = "remind"
    const val DUOS = "remind-duos"
    // Duo and personal jars have no circle settings: Sunday evening.
    private const val DUO_WEEKDAY = 7
    private val DUO_TIME = LocalTime(19, 0)

    fun slots(circles: List<Circle>, muted: Set<String>): List<Slot> =
        circles.filter { it.id !in muted }.map { Slot("remind-circle-${it.id}", it.id, it.reminderWeekday, it.reminderTime) } +
            Slot(DUOS, null, DUO_WEEKDAY, DUO_TIME)

    fun delay(now: Instant, slot: Slot): Duration = (nextReminder(now, slot.weekday, slot.time) - now).coerceAtLeast(Duration.ZERO)

    /** Queues every slot that has no run with the same day and time ([replace] names slots to redo anyway) and cancels the reminder work of any circle no longer listed (muted or left). */
    suspend fun apply(context: Context, slots: List<Slot>, now: Instant, replace: Set<String> = emptySet()) {
        val wm = WorkManager.getInstance(context)
        slots.forEach { slot ->
            // A queued run with the same day and time stays (it may be overdue and will run when the phone wakes);
            // only a real change, or a missing run, replaces it.
            val queued = withContext(Dispatchers.IO) { wm.getWorkInfosForUniqueWork(slot.name).get() }
                .any { !it.state.isFinished && atTag(slot) in it.tags }
            if (!queued || slot.name in replace) enqueue(wm, slot, now, ExistingWorkPolicy.REPLACE)
        }
        val keep = slots.map { it.name }.toSet()
        withContext(Dispatchers.IO) { wm.getWorkInfosByTag(TAG).get() }
            .filter { !it.state.isFinished }
            .flatMap { it.tags }.filter { it.startsWith("remind-") && it !in keep }.toSet()
            .forEach { wm.cancelUniqueWork(it) }
    }

    /** Sign-out or account delete: nothing should be posted for the next user. */
    fun cancelAll(context: Context) { WorkManager.getInstance(context).cancelAllWorkByTag(TAG) }

    private fun atTag(slot: Slot) = "at-${slot.weekday}-${slot.time.hour}:${slot.time.minute}"

    /** The worker's own next run: appended, so it does not cancel the run that is still posting. */
    fun enqueueNext(context: Context, slot: Slot, now: Instant) =
        enqueue(WorkManager.getInstance(context), slot, now, ExistingWorkPolicy.APPEND_OR_REPLACE)

    private fun enqueue(wm: WorkManager, slot: Slot, now: Instant, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay(now, slot).inWholeMilliseconds, TimeUnit.MILLISECONDS)
            .setInputData(ReminderWorker.input(slot))
            .addTag(TAG).addTag(slot.name).addTag(atTag(slot))
            .build()
        wm.enqueueUniqueWork(slot.name, policy, request)
    }
}
