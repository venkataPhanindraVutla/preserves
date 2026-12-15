package app.jar.seal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

class OpeningsTest {
    private fun i(s: String) = Instant.parse(s)

    @Test fun nextMatchesSql() {
        assertEquals(i("2027-06-30T20:00:00+05:30"), Openings.next(i("2027-01-01T00:00:00+05:30")))
        assertEquals(i("2027-06-30T20:00:00+05:30"), Openings.next(i("2027-06-30T19:59:00+05:30")))
        assertEquals(i("2027-12-31T20:00:00+05:30"), Openings.next(i("2027-06-30T20:00:00+05:30")))
        assertEquals(i("2028-06-30T20:00:00+05:30"), Openings.next(i("2027-12-31T20:00:00+05:30")))
    }

    @Test fun startIsTheTestRun() {
        Openings.useStart(null)
        assertEquals(i("2026-12-15T00:00:00+05:30"), Openings.start)
        assertFalse(Openings.checkBuild)
    }

    @Test fun checkBuildOverrideMovesTheStart() {
        try {
            Openings.useStart(i("2026-12-14T00:00:00Z"))
            assertEquals(i("2026-12-14T00:00:00Z"), Openings.start)
            assertTrue(Openings.checkBuild)
        } finally { Openings.useStart(null) }
        assertEquals(i("2026-12-15T00:00:00+05:30"), Openings.start)
    }

    @Test fun weekKeyUsesKolkataMonday() {
        assertEquals(LocalDate(2027, 1, 4), Openings.weekKey(i("2027-01-10T23:30:00+05:30")))
        assertEquals(LocalDate(2027, 1, 11), Openings.weekKey(i("2027-01-10T18:30:00Z")))
    }
}
