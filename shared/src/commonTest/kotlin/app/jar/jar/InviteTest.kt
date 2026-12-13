package app.jar.jar

import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InviteTest {
    @Test fun circleLinkParses() = assertEquals(Invite.Circle("AB12CD"), parseInvite("app.jar://join/ab12cd"))

    @Test fun duoLinkWithHints() =
        assertEquals(Invite.Duo("ABC123", "Priya Rao", JarKind.Beauty), parseInvite("app.jar://duo/abc123?from=Priya%20Rao&kind=beauty"))

    @Test fun duoLinkWithoutHintsIsGeneric() = assertEquals(Invite.Duo("ABC123"), parseInvite("app.jar://duo/ABC123"))

    @Test fun codesAreNormalisedLikeTheModel() {
        assertEquals(Invite.Duo("AB12CD"), parseInvite("app.jar://duo/%20ab12cd%20"))
        assertEquals(cleanCode("  ab12cd "), "AB12CD")
    }

    @Test fun innerSpacesAreDropped() = assertEquals("AB12CD", cleanCode("AB 12CD\t"))

    @Test fun badLinksAreIgnored() {
        assertNull(parseInvite("https://example.com/duo/ABC"))
        assertNull(parseInvite("app.jar://duo/"))
        assertNull(parseInvite("app.jar://other/ABC"))
    }

    @Test fun unknownKindIsDropped() = assertNull((parseInvite("app.jar://duo/ABC123?kind=nope") as Invite.Duo).kind)

    @Test fun shareLinkRoundTrips() {
        val jar = Jar("j", null, JarKind.Songs, Visibility.Duo, code = "ABC123")
        assertEquals(Invite.Duo("ABC123", "Zoë & Sam", JarKind.Songs), parseInvite(duoShareLink(jar, "Zoë & Sam")!!))
    }
}
