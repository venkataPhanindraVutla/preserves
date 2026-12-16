package app.jar.jar

import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val B = "https://venkataphanindravutla.github.io"

class InviteTest {
    @Test fun circleLinkParses() = assertEquals(Invite.Circle("AB12CD"), parseInvite("app.jar://join/ab12cd"))

    @Test fun duoLinkWithHints() =
        assertEquals(Invite.Duo("ABC123", "Priya Rao"), parseInvite("app.jar://duo/abc123?from=Priya%20Rao&kind=beauty"))

    @Test fun duoLinkWithoutHintsIsGeneric() = assertEquals(Invite.Duo("ABC123"), parseInvite("app.jar://duo/ABC123"))

    @Test fun codesAreNormalisedLikeTheModel() {
        assertEquals(Invite.Duo("AB12CD"), parseInvite("app.jar://duo/%20ab12cd%20"))
        assertEquals(cleanCode("  ab12cd "), "AB12CD")
    }

    @Test fun innerSpacesAreDropped() = assertEquals("AB12CD", cleanCode("AB 12CD\t"))

    @Test fun badLinksAreIgnored() {
        val p = "https://venkataphanindravutla.github.io/preserves/p/"
        assertNull(parseInvite("https://example.com/duo/ABC"))
        assertNull(parseInvite("app.jar://duo/"))
        assertNull(parseInvite("https://evil.example/preserves/p/?j=X7K2Q9"))
        assertNull(parseInvite("https://venkataphanindravutla.github.io/p/?j=X7K2Q9"))
        assertNull(parseInvite("https://venkataphanindravutla.github.io/p/j/X7K2Q9"))
        assertNull(parseInvite("${p}?j=X7K2Q9&c=Q4M8T2"))
        assertNull(parseInvite(p))
        assertNull(parseInvite("${p}?j="))
        assertNull(parseInvite("${p}?x=X7K2Q9"))
        assertNull(parseInvite("https://venkataphanindravutla.github.io.evil.com/preserves/p/?j=X7K2Q9"))
        assertNull(parseInvite("https://venkataphanindravutla.github.io@evil.example/preserves/p/?j=X7K2Q9"))
        assertNull(parseInvite("http://venkataphanindravutla.github.io/preserves/p/?j=X7K2Q9"))
        assertNull(parseInvite("app.jar://other/ABC"))
    }

    @Test fun appLinksStillParse() {
        assertEquals(Invite.Duo("X7K2Q9"), parseInvite("app.jar://duo/X7K2Q9"))
        assertEquals(Invite.Circle("X7K2Q9"), parseInvite("app.jar://join/X7K2Q9"))
    }

    /** Links shared before Emoria name what went in. */
    @Test fun aKindInAnOlderLinkIsIgnored() = assertEquals(Invite.Duo("ABC123"), parseInvite("app.jar://duo/ABC123?kind=nope"))

    @Test fun shareLinkRoundTrips() {
        val jar = Jar("j", null, JarKind.Songs, Visibility.Duo, code = "ABC123")
        assertEquals(Invite.Duo("ABC123", "Zoë & Sam"), parseInvite(duoShareLink(jar, "Zoë & Sam")!!))
    }

    @Test fun httpsDuoLinkWithHints() =
        assertEquals(Invite.Duo("X7K2Q9", "Priya"), parseInvite("$B/preserves/p/?j=X7K2Q9&from=Priya&kind=worries"))

    @Test fun httpsHostIsCaseInsensitive() = assertEquals(Invite.Duo("X7K2Q9"), parseInvite("HTTPS://VenkataPhanindraVutla.GitHub.io/preserves/p/?j=x7k2q9"))

    @Test fun httpsCircleLinkDropsSpaces() {
        assertEquals(Invite.Circle("AB12CD"), parseInvite("$B/preserves/p/index.html?c=ab 12cd"))
        assertEquals(Invite.Circle("AB12CD"), parseInvite("$B/preserves/p/?c=ab%2012cd"))
    }

    @Test fun circleHintsAreTrimmedAndCapped() {
        val long = "x".repeat(60)
        assertEquals(Invite.Circle("Q4M8T2", "Priya Rao", "The Gang"), parseInvite("$B/preserves/p/?c=q4m8t2&from=%20Priya%20Rao%20&name=The+Gang"))
        assertEquals(40, (parseInvite("$B/preserves/p/?c=Q4M8T2&name=$long") as Invite.Circle).name!!.length)
    }

    @Test fun openButtonLinksKeepTheirHints() {
        assertEquals(Invite.Circle("AB12CD", "Priya", "Sunday Gang"), parseInvite("app.jar://join/AB12CD?from=Priya&name=Sunday%20Gang"))
        assertEquals(Invite.Duo("AB12CD", "Priya"), parseInvite("app.jar://duo/AB12CD?from=Priya&kind=songs"))
    }

    @Test fun linksUseTheProjectSiteBase() {
        assertEquals("$B/preserves/p/", INVITE_BASE)
        assertEquals("$B/preserves/p/?j=ABC123", Jar("j", null, JarKind.Songs, Visibility.Duo, code = "ABC123").inviteLink)
        assertEquals("$B/preserves/p/?c=Q4M8T2", circleLink("Q4M8T2"))
    }

    @Test fun circleShareLinkRoundTrips() {
        val circle = app.jar.circle.Circle("c1", "Zoë & Co", "Q4M8T2", 3, kotlinx.datetime.LocalTime(18, 0))
        assertEquals(Invite.Circle("Q4M8T2", "Asha K", "Zoë & Co"), parseInvite(circleShareLink(circle, "Asha K")))
    }
}
