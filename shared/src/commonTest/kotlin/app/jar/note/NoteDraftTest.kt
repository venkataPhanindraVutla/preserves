package app.jar.note

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class NoteDraftTest {
    private fun d(kind: JarKind, body: String = "x", block: NoteDraft.() -> NoteDraft = { this }) =
        NoteDraft("n", "j", kind, Instant.fromEpochSeconds(0), body = body).block()

    @Test fun empty() {
        assertEquals(DraftProblem.Empty, d(JarKind.Beauty, "").problem())
        assertEquals(DraftProblem.Empty, d(JarKind.Beauty, "   ").problem())
    }

    @Test fun tooLong() = JarKind.entries.forEach {
        assertNull(d(it, "x".repeat(10000)).problem(), it.key)
        assertEquals(DraftProblem.TooLong, d(it, "x".repeat(10001)).problem(), it.key)
    }

    @Test fun lengthCountsCodePoints() {
        assertNull(d(JarKind.Lessons, "🫙".repeat(10000)).problem())
        assertEquals(DraftProblem.TooLong, d(JarKind.Lessons, "🫙".repeat(10001)).problem())
    }

    @Test fun badLink() {
        assertEquals(DraftProblem.BadLink, d(JarKind.Songs) { copy(linkUrl = "ftp://x") }.problem())
        assertEquals(DraftProblem.BadLink, d(JarKind.Songs) { copy(linkUrl = "https://a b") }.problem())
        assertNull(d(JarKind.Songs, "") { copy(linkUrl = "https://x.in/s") }.problem())
    }

    /** Half a place is asked to be finished, in any jar; a places jar no longer needs one. */
    @Test fun aPlaceIsWholeOrNotThere() = JarKind.entries.forEach {
        assertEquals(DraftProblem.NeedsPlace, d(it) { copy(placeName = "Cafe") }.problem(), it.key)
        assertEquals(DraftProblem.NeedsPlace, d(it) { copy(lat = 17.4, lng = 78.4) }.problem(), it.key)
        assertEquals(DraftProblem.NeedsPlace, d(it) { copy(placeName = " ", lat = 17.4, lng = 78.4) }.problem(), it.key)
        assertNull(d(it, "") { copy(placeName = "Cafe", lat = 17.4, lng = 78.4) }.problem(), it.key)
        assertNull(d(it).problem(), it.key)
    }

    @Test fun everyJarTakesEverything() = JarKind.entries.forEach {
        assertNull(d(it) { copy(photoFile = "p.jpg", voiceFile = "v.m4a", linkUrl = "https://x.in", placeName = "Cafe", lat = 1.0, lng = 2.0) }.problem(), it.key)
        assertNull(d(it, "") { copy(photoFile = "p.jpg") }.problem(), it.key)
        assertNull(d(it, "") { copy(voiceFile = "v.m4a") }.problem(), it.key)
    }

    @Test fun visibility() {
        assertEquals(false, Visibility.Private.isShared)
        assertEquals(true, Visibility.Duo.isShared)
    }
}
