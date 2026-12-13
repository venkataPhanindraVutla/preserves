package app.jar.remind

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalTime
import kotlin.time.Instant

class RemindersTest {
    private fun i(s: String) = Instant.parse(s)
    private val seven = LocalTime(19, 0)

    @Test fun sundayEarlierToday() =
        assertEquals(i("2027-01-10T19:00:00+05:30"), nextReminder(i("2027-01-10T18:00:00+05:30"), 7, seven))

    @Test fun exactlyNowGoesNextWeek() =
        assertEquals(i("2027-01-17T19:00:00+05:30"), nextReminder(i("2027-01-10T19:00:00+05:30"), 7, seven))

    @Test fun otherWeekday() =
        assertEquals(i("2027-01-11T19:00:00+05:30"), nextReminder(i("2027-01-10T20:00:00+05:30"), 1, seven))
}
