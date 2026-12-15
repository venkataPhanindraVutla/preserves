package app.jar.jar

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.jar.circle.Member
import app.jar.note.EditableNote
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.seal.Openings
import app.jar.ui.theme.JarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JarScreenTest {
    @get:Rule val rule = createComposeRule()
    private val now = Openings.start + 1.hours
    private val private = Jar("j1", "c1", JarKind.Beauty, Visibility.Private)
    private val summary = JarSummary(12, 40, 9, false, Openings.next(now))

    private fun show(state: JarState, jar: Jar = state.jar) {
        rule.setContent { JarTheme { JarContent(state.copy(jar = jar), "u1", "Asha", {}, {}, {}, {}, {}, {}) } }
    }

    @Test
    fun noContentOfSealedNotesShown() {
        val mine = EditableNote("n1", "j1", now - 2.hours, body = "dear diary, my secret")
        show(JarState(private, summary = summary, now = now, editable = listOf(mine)))
        rule.onNodeWithText("12 notes · 9 weeks").assertExists()
        rule.onNodeWithText("dear diary", substring = true).assertDoesNotExist()
    }

    @Test
    fun dropDisabledBeforeStart() {
        show(JarState(private, summary = summary, now = Openings.start - 1.hours, notStarted = true, countdown = 1.hours))
        rule.onNodeWithText("Drop this week's note").assertIsNotEnabled()
        rule.onNodeWithText("Preserves opens for notes in 1 h").assertExists()
    }

    @Test
    fun pendingChipShowsCount() {
        show(JarState(private, summary = summary, now = now, pendingDrafts = 2))
        rule.onNodeWithText("2 waiting to upload").assertExists()
    }

    @Test
    fun editableNoteShowsTimeLeft() {
        show(JarState(private, summary = summary, now = now, editable = listOf(EditableNote("n1", "j1", now - 21.hours))))
        rule.onNodeWithText("Sealing in 3 h").assertExists()
    }

    @Test
    fun sharedJarSaysWhoReads() {
        val duo = Jar("j2", null, JarKind.Beauty, Visibility.Duo, code = "ABC123")
        val readers = listOf(Member("u1", "Asha", "🦊"), Member("u2", "Priya", "🌻"))
        show(JarState(duo, readers = readers, summary = summary, now = now))
        rule.onNodeWithText("You and Priya read it on 31 December").assertExists()
        rule.onNodeWithText("ABC123").assertDoesNotExist()
    }

    @Test
    fun levelFollowsTotalForSharedAndMineForPrivate() {
        assertEquals(12 / 27f, jarLevel(private, summary))
        assertEquals(13 / 27f, jarLevel(private.copy(visibility = Visibility.Circle), summary.copy(totalNotes = 13)))
        assertEquals(1f, jarLevel(private.copy(visibility = Visibility.Duo), summary))
    }

    @Test
    fun kindPromptsMatchSpec() {
        val spec = mapOf(
            JarKind.Beauty to "Something beautiful that happened", JarKind.Worries to "What's weighing on you?",
            JarKind.Firsts to "A first time this week", JarKind.Lessons to "One thing you learned",
            JarKind.Letters to "Write to yourself in six months", JarKind.Songs to "The song of your week",
            JarKind.Places to "Where were you?", JarKind.OutOfContext to "Something someone said, out of context",
        )
        var kind by mutableStateOf(JarKind.Beauty)
        rule.setContent { JarTheme { JarContent(JarState(private.copy(kind = kind), now = now), "u1", "Asha", {}, {}, {}, {}, {}, {}) } }
        spec.forEach { (k, text) ->
            kind = k
            rule.waitForIdle()
            rule.onNodeWithText(text).assertExists()
        }
    }

    @Test
    fun duoWithOneMemberShowsInvite() {
        val duo = Jar("j2", null, JarKind.Beauty, Visibility.Duo, code = "ABC123")
        var shared = ""
        rule.setContent { JarTheme { JarContent(JarState(duo, readers = listOf(Member("u1", "Asha", "🦊")), summary = summary, now = now), "u1", "Asha", {}, {}, {}, {}, {}, { shared = it }) } }
        rule.onNodeWithText("Waiting for your friend").assertExists()
        rule.onNodeWithText("Code ABC123").assertExists()
        rule.onNodeWithText("Invite again").performScrollTo().performClick()
        assertEquals("Fill a Beauty jar with me. It's sealed till 31 December, 8 pm, then we read each other's notes. https://venkataphanindravutla.github.io/preserves/p/?j=ABC123&from=Asha&kind=beauty", shared)
    }

    private val circleJar = Jar("j3", "c1", JarKind.Beauty, Visibility.Circle, createdBy = "u2")
    private fun menu(jar: Jar, me: String = "u1", onShare: (String) -> Unit = {}, onRename: (String?) -> Unit = {}, onLeave: () -> Unit = {}) {
        rule.setContent { JarTheme { JarContent(JarState(jar, summary = summary, now = now), me, "Asha", {}, {}, {}, {}, {}, onShare, onRename = onRename, onLeave = onLeave) } }
        rule.onNodeWithContentDescription("Jar menu").performClick()
    }

    @Test
    fun menuHidesRenameForNonMaker() {
        menu(circleJar)
        rule.onNodeWithText("Invite again").assertExists()
        rule.onNodeWithText("Rename").assertDoesNotExist()
        rule.onNodeWithText("Leave this jar").assertExists()
    }

    @Test
    fun makerCanRenameAndEmptyClears() {
        var renamed: String? = "unset"
        menu(circleJar.copy(createdBy = "u1"), onRename = { renamed = it })
        rule.onNodeWithText("Rename").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("Goa trip")
        rule.onNodeWithText("Save").performClick()
        assertEquals("Goa trip", renamed)
    }

    @Test
    fun menuInviteSharesTheCircleJarsNothingForPrivate() {
        menu(private.copy(createdBy = "u1"))
        rule.onNodeWithText("Invite again").assertDoesNotExist()
        // The private jar is shared per kind: it has no name of its own, even for its maker.
        rule.onNodeWithText("Rename").assertDoesNotExist()
    }

    @Test
    fun leavingALoneDuoSaysTheJarGoes() {
        menu(Jar("j9", null, JarKind.Beauty, Visibility.Duo, code = "ABC123", createdBy = "u1", memberCount = 1, leaveDeletes = true))
        rule.onNodeWithText("Leave this jar").performClick()
        rule.onNodeWithText("You're the only one in it. The jar and its notes go for good.").assertExists()
    }

    @Test
    fun fullDuoHasNoInviteAgain() {
        val duo = Jar("j9", null, JarKind.Beauty, Visibility.Duo, code = "ABC123", createdBy = "u1", memberCount = 2)
        rule.setContent { JarTheme { JarContent(JarState(duo, readers = listOf(Member("u1", "Asha", "🦊"), Member("u2", "Bo", "🐻")), summary = summary, now = now), "u1", "Asha", {}, {}, {}, {}, {}, {}) } }
        rule.onNodeWithContentDescription("Jar menu").performClick()
        rule.onNodeWithText("Invite again").assertDoesNotExist()
        rule.onNodeWithText("Leave this jar").assertExists()
    }

    private val me = Member("u1", "Asha", "🦊")
    private val friend = Member("u2", "Bo", "🐻")
    private fun duoLeave(readers: List<Member>, memberCount: Int = 0) {
        // Opened outside Home: leaveDeletes is the default false.
        val duo = Jar("j9", null, JarKind.Beauty, Visibility.Duo, code = "ABC123", createdBy = "u1", memberCount = memberCount, leaveDeletes = false)
        rule.setContent { JarTheme { JarContent(JarState(duo, readers = readers, summary = summary, now = now), "u1", "Asha", {}, {}, {}, {}, {}, {}) } }
        rule.onNodeWithContentDescription("Jar menu").performClick()
        rule.onNodeWithText("Leave this jar").performClick()
    }

    @Test
    fun duoLeaveSaysJarGoesWhenReadersAreJustMe() {
        duoLeave(listOf(me))
        rule.onNodeWithText("You're the only one in it. The jar and its notes go for good.").assertExists()
    }

    @Test
    fun duoLeaveSaysNotesStayWhenFriendIsIn() {
        duoLeave(listOf(me, friend))
        rule.onNodeWithText("Your sealed notes stay for the others to read on 31 December.").assertExists()
    }

    @Test
    fun duoLeaveIsCautiousWhileReadersLoad() {
        duoLeave(emptyList())
        rule.onNodeWithText("You're the only one in it. The jar and its notes go for good.").assertExists()
    }

    @Test
    fun fullDuoWithOneReaderOffersNoInvitePanel() {
        val duo = Jar("j9", null, JarKind.Beauty, Visibility.Duo, code = "ABC123", createdBy = "u1", memberCount = 2)
        rule.setContent { JarTheme { JarContent(JarState(duo, readers = listOf(me), summary = summary, now = now), "u1", "Asha", {}, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("Waiting for your friend").assertDoesNotExist()
        rule.onNodeWithText("Code ABC123").assertDoesNotExist()
    }

    @Test
    fun leaveConfirmationCopyDependsOnVisibility() {
        menu(circleJar)
        rule.onNodeWithText("Leave this jar").performClick()
        rule.onNodeWithText("Your sealed notes stay for the others to read on 31 December.").assertExists()
    }

    @Test
    fun leavePrivateJarWarnsAndConfirms() {
        var left = false
        menu(private, onLeave = { left = true })
        rule.onNodeWithText("Leave this jar").performClick()
        rule.onNodeWithText("Your notes in it become unreachable, even on opening day.").assertExists()
        rule.onNodeWithText("Leave").performClick()
        assertTrue(left)
    }

    @Test
    fun circleJarInviteSharesTheCircleLink() {
        var shared = ""
        val circle = app.jar.circle.Circle("c1", "The Gang", "Q4M8T2", 7, kotlinx.datetime.LocalTime(18, 0))
        rule.setContent { JarTheme { JarContent(JarState(circleJar, summary = summary, now = now), "u1", "Asha", {}, {}, {}, {}, {}, { shared = it }, circle = circle) } }
        rule.onNodeWithContentDescription("Jar menu").performClick()
        rule.onNodeWithText("Invite again").performClick()
        assertEquals("Join The Gang on Preserves. Our jars open on 31 December, 8 pm. https://venkataphanindravutla.github.io/preserves/p/?c=Q4M8T2&from=Asha&name=The%20Gang", shared)
    }
}
