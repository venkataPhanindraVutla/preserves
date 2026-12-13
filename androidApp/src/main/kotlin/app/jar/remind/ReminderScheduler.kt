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

/** One weekly reminder: a circle's (or the duos', [circleId] null) weekday (1=Mon..7=Sun) and time, in Kolkata. */
data class Slot(val name: String, val circleId: String?, val weekday: Int, val time: LocalTime)

object ReminderScheduler {
    const val TAG = "remind"
    const val DUOS = "remind-duos"
    // Duo jars have no circle settings: Sunday evening.
    private const val DUO_WEEKDAY = 7
    private val DUO_TIME = LocalTime(19, 0)

    fun slots(circles: List<Circle>, muted: Set<String>): List<Slot> =
        circles.filter { it.id !in muted }.map { Slot("remind-circle-${it.id}", it.id, it.reminderWeekday, it.reminderTime) } +
            Slot(DUOS, null, DUO_WEEKDAY, DUO_TIME)

    fun delay(now: Instant, slot: Slot): Duration = (nextReminder(now, slot.weekday, slot.time) - now).coerceAtLeast(Duration.ZERO)

    /** Replaces every slot's work and cancels the reminder work of any circle no longer listed (muted or left). */
    suspend fun apply(context: Context, slots: List<Slot>, now: Instant) {
        val wm = WorkManager.getInstance(context)
        slots.forEach { enqueue(wm, it, now, ExistingWorkPolicy.REPLACE) }
        val keep = slots.map { it.name }.toSet()
        withContext(Dispatchers.IO) { wm.getWorkInfosByTag(TAG).get() }
            .filter { !it.state.isFinished }
            .flatMap { it.tags }.filter { it.startsWith("remind-") && it !in keep }.toSet()
            .forEach { wm.cancelUniqueWork(it) }
    }

    /** The worker's own next run: appended, so it does not cancel the run that is still posting. */
    fun enqueueNext(context: Context, slot: Slot, now: Instant) =
        enqueue(WorkManager.getInstance(context), slot, now, ExistingWorkPolicy.APPEND_OR_REPLACE)

    private fun enqueue(wm: WorkManager, slot: Slot, now: Instant, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay(now, slot).inWholeMilliseconds, TimeUnit.MILLISECONDS)
            .setInputData(ReminderWorker.input(slot))
            .addTag(TAG).addTag(slot.name)
            .build()
        wm.enqueueUniqueWork(slot.name, policy, request)
    }
}
