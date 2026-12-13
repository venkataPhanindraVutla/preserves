package app.jar.seal

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Mirrors the SQL jar_next_opening: 30 Jun and 31 Dec, 20:00 Asia/Kolkata. */
object Openings {
    val zone = TimeZone.of("Asia/Kolkata")
    val start: Instant = LocalDate(2027, 1, 1).atStartOfDayIn(zone)

    fun next(after: Instant): Instant {
        val year = after.toLocalDateTime(zone).year
        return (year..year + 1).flatMap { y ->
            listOf(LocalDate(y, 6, 30), LocalDate(y, 12, 31)).map { it.atTime(LocalTime(20, 0)).toInstant(zone) }
        }.first { it > after }
    }

    /** The Monday (Kolkata) of the week containing [at]. */
    fun weekKey(at: Instant): LocalDate {
        val d = at.toLocalDateTime(zone).date
        return d.minus(DatePeriod(days = d.dayOfWeek.ordinal))
    }
}
