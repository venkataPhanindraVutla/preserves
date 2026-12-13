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

    @Test fun tooLong() {
        assertEquals(DraftProblem.TooLong, d(JarKind.Lessons, "x".repeat(2001)).problem())
        assertNull(d(JarKind.Lessons, "x".repeat(2000)).problem())
        assertNull(d(JarKind.Letters, "x".repeat(10000)).problem())
        assertEquals(DraftProblem.TooLong, d(JarKind.Letters, "x".repeat(10001)).problem())
    }

    @Test fun lengthCountsCodePoints() {
        assertNull(d(JarKind.Lessons, "🫙".repeat(2000)).problem())
        assertEquals(DraftProblem.TooLong, d(JarKind.Lessons, "🫙".repeat(2001)).problem())
    }

    @Test fun badLink() {
        assertEquals(DraftProblem.BadLink, d(JarKind.Songs) { copy(linkUrl = "ftp://x") }.problem())
        assertEquals(DraftProblem.BadLink, d(JarKind.Songs) { copy(linkUrl = "https://a b") }.problem())
        assertNull(d(JarKind.Songs, "") { copy(linkUrl = "https://x.in/s") }.problem())
    }

    @Test fun needsPlace() {
        assertEquals(DraftProblem.NeedsPlace, d(JarKind.Places) { copy(placeName = "Cafe") }.problem())
        assertEquals(DraftProblem.NeedsPlace, d(JarKind.Places) { copy(lat = 17.4, lng = 78.4) }.problem())
        assertEquals(DraftProblem.NeedsPlace, d(JarKind.Places, "") .problem())
        assertNull(d(JarKind.Places, "") { copy(placeName = "Cafe", lat = 17.4, lng = 78.4) }.problem())
    }

    @Test fun notAllowed() {
        assertEquals(DraftProblem.NotAllowed, d(JarKind.Beauty) { copy(linkUrl = "https://x.in") }.problem())
        assertEquals(DraftProblem.NotAllowed, d(JarKind.Lessons) { copy(photoFile = "p.jpg") }.problem())
        assertEquals(DraftProblem.NotAllowed, d(JarKind.Lessons) { copy(placeName = "Cafe", lat = 1.0, lng = 1.0) }.problem())
    }

    @Test fun validEachKind() {
        JarKind.entries.forEach { assertNull(d(it).let { n ->
            if (it == JarKind.Places) n.copy(placeName = "Cafe", lat = 1.0, lng = 2.0) else n
        }.problem(), it.key) }
        assertNull(d(JarKind.Beauty) { copy(photoFile = "p.jpg", voiceFile = "v.m4a") }.problem())
    }

    @Test fun visibility() {
        assertEquals(false, Visibility.Private.isShared)
        assertEquals(true, Visibility.Duo.isShared)
    }
}
