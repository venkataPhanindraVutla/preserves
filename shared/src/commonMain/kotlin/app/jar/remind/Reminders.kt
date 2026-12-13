package app.jar.remind

import app.jar.seal.Openings
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Next [weekday] (1=Mon..7=Sun) at [time] in Kolkata, strictly after [now]. */
fun nextReminder(now: Instant, weekday: Int, time: LocalTime): Instant {
    val today = now.toLocalDateTime(Openings.zone).date
    val ahead = (weekday - (today.dayOfWeek.ordinal + 1) + 7) % 7
    val first = today.plus(DatePeriod(days = ahead)).atTime(time).toInstant(Openings.zone)
    return if (first > now) first else today.plus(DatePeriod(days = ahead + 7)).atTime(time).toInstant(Openings.zone)
}
