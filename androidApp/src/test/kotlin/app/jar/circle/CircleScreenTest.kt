package app.jar.circle

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.home.HomeState
import app.jar.jar.HomeJar
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.seal.Openings
import app.jar.ui.theme.JarTheme
import kotlin.test.assertTrue
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.hours

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h873dp")
class CircleScreenTest {
    @get:Rule val rule = createComposeRule()
    private val now = Openings.start + 1.hours
    private val gang = Circle("c1", "Sunday Gang", "K7M2QX", 7, LocalTime(18, 0), "u1")
    private val asha = Member("u1", "Asha", "🫙")
    private val priya = Member("u2", "Priya", "🌻")
    private val both = CircleState(listOf(priya, asha), loaded = true)
    private val noSignal = Notice(Msg.NO_SIGNAL)
    private val taps = mutableListOf<String>()

    private fun jar(id: String, name: String?, members: Int = 5, dropped: Int = 3, mine: Boolean = false, circle: String? = "c1") = HomeJar(
        id, circle, "Sunday Gang", JarKind.Worries, if (circle == null) Visibility.Private else Visibility.Circle, name,
        memberCount = members, droppedCount = dropped, myDropped = mine, nextOpening = Openings.next(now),
    )
    private fun home(vararg jars: HomeJar) = HomeState(jars.toList(), loading = false)

    /** The group as [me] sees it, with everything tapped written to [taps]. */
    private fun show(
        state: CircleState = both, home: HomeState = home(), me: String = "u1", circle: Circle = gang, notice: Notice? = null, leaving: Boolean = false, deleting: Boolean = false,
        backHandler: @androidx.compose.runtime.Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
    ) = rule.setContent {
        JarTheme {
            CircleContent(
                circle, state, home, me, "Asha", now, notice, leaving, deleting,
                onBack = { taps += "back" }, onShare = { taps += it }, onCopy = { taps += "copy $it" }, onOpenJar = { taps += "open $it" },
                onDrop = { taps += "note ${it.id}" }, onNewJar = { taps += "new" }, onReminder = { d, t -> taps += "remind $d $t" },
                onRemove = { taps += "remove ${it.userId}" }, onRename = { taps += "rename $it" }, onNewCode = { taps += "code" },
                onDelete = { taps += "delete" }, onLeave = { taps += "leave" }, onRetry = { taps += "retry" }, backHandler = backHandler,
            )
        }
    }

    private fun tap(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); rule.waitForIdle() }
    private fun gone(vararg texts: String) = texts.forEach { rule.onNodeWithText(it).assertDoesNotExist() }
    private fun there(vararg texts: String) = texts.forEach { rule.onNodeWithText(it).assertExists() }

    @Test
    fun theInviteBesideThePeopleSendsTheGroupLink() {
        show()
        tap("Invite")
        assertEquals(listOf("Join Sunday Gang on Preserves. Our jars open on 31 December, 8 pm. https://venkataphanindravutla.github.io/preserves/p/?c=K7M2QX&from=Asha&name=Sunday%20Gang"), taps)
    }

    @Test
    fun iComeFirstAsYouThenTheOthersByName() {
        show()
        gone("Asha")
        val x = listOf("You", "Priya", "Invite").map { rule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.left }
        assertEquals(x.sorted(), x)
    }

    @Test
    fun theCodeIsThereToReadAndCopy() {
        show()
        there("K7M2QX")
        tap("Copy")
        assertEquals(listOf("copy K7M2QX"), taps)
    }

    @Test
    fun changingTheReminderSavesTheDayAndTime() {
        show()
        there("Sundays, 6 pm")
        tap("Reminder")
        tap("Fridays")
        rule.onNodeWithText("Later").performClick()
        there("6:30 pm")
        rule.onNodeWithText("Save reminder").performClick()
        assertEquals(listOf("remind 5 18:30"), taps)
        gone("Save reminder")
    }

    @Test
    fun eachOfTheGroupsJarsSaysItsNameKindAndWeekAndCanBeOpenedOrAddedTo() {
        show(home = home(jar("a", "Late night worries"), jar("b", null, dropped = 1), jar("z", "Other", circle = "c2"), jar("p", "My own", circle = null)))
        there("Jars in this group", "Late night worries", "Worries · 3 of 5 added this week", "Worries", "1 of 5 added this week")
        gone("Other", "My own")
        rule.onNodeWithContentDescription("Add a note to Late night worries").performScrollTo().performClick()
        tap("Late night worries")
        assertEquals(listOf("note a", "open a"), taps)
    }

    @Test
    fun aloneInAGroupNothingReadsZeroOfOne() {
        show(CircleState(listOf(asha), loaded = true), home(jar("a", null, members = 1, dropped = 0), jar("b", "Goa", members = 1, dropped = 1, mine = true)))
        there("You", "Invite", "Waiting for your note", "Worries · Added this week")
        rule.onNodeWithText("of 1", substring = true).assertDoesNotExist()
    }

    @Test
    fun aGroupWithNoJarsSaysSoAndOffersTheFirst() {
        show()
        there("No jars yet. Start the first one.")
        rule.onNodeWithText("Start a jar for this group").assertHeightIsEqualTo(52.dp).performClick()
        assertEquals(listOf("new"), taps)
    }

    @Test
    fun theMakerCanRenameDeleteAndMakeANewCode() {
        show()
        tap("Rename")
        rule.onNode(hasSetTextAction()).performTextReplacement("Goa people")
        rule.onNodeWithText("Save").performClick()
        tap("New code")
        there("Old invite links stop working.")
        assertEquals(listOf("rename Goa people"), taps)
        rule.onNodeWithText("Make new code").performClick()
        tap("Delete")
        there("Delete Sunday Gang?")
        rule.onNodeWithText("Delete group").performClick()
        assertEquals(listOf("rename Goa people", "code", "delete"), taps)
    }

    @Test
    fun aMemberCanLeaveButNotManage() {
        show(me = "u2")
        gone("Rename", "Delete", "New code")
        there("Copy", "Reminder", "Invite")
        tap("Leave group")
        there("Leave Sunday Gang?")
        assertEquals(emptyList(), taps)
        rule.onNodeWithText("Leave").performClick()
        assertEquals(listOf("leave"), taps)
    }

    @Test
    fun theMakerTapsAPersonToRemoveThemAfterConfirming() {
        show()
        rule.onNodeWithText("You").assertHasNoClickAction()
        tap("Priya")
        assertEquals(emptyList(), taps)
        there("Remove Priya from Sunday Gang?")
        rule.onNodeWithText("Remove them").performClick()
        assertEquals(listOf("remove u2"), taps)
    }

    @Test
    fun membersCannotRemoveAnyone() {
        show(me = "u2")
        rule.onNodeWithText("Asha").assertHasNoClickAction()
        gone("Tap a person to remove them.")
    }

    @Test
    fun backClosesAnOpenQuestionNotTheScreen() {
        var enabled = false
        var back: () -> Unit = {}
        show { e, b -> SideEffect { enabled = e; back = b } }
        assertFalse(enabled)
        tap("Leave group")
        assertEquals(true, enabled)
        rule.runOnIdle { back() }
        gone("Leave Sunday Gang?")
        assertEquals(emptyList(), taps)
    }

    @Test
    fun placeholdersShowUntilThePeopleAndJarsLoad() {
        rule.mainClock.autoAdvance = false // placeholders breathe without end
        show(CircleState(), HomeState(loading = true))
        there("Sunday Gang", "Start a jar for this group", "Leave group")
        rule.onNodeWithContentDescription("Loading this group").assertExists()
        rule.onNodeWithContentDescription("Loading its jars").assertExists()
        gone("No jars yet. Start the first one.", "You")
    }

    @Test
    fun aFailedLoadSaysSoOnceAndCanTryAgain() {
        show(CircleState(error = noSignal), HomeState(loading = false, error = noSignal))
        rule.onNodeWithContentDescription("Loading this group").assertDoesNotExist()
        there("No signal. Try again when you're back online.")
        gone("No jars yet. Start the first one.")
        tap("Try again")
        assertEquals(listOf("retry"), taps)
    }

    @Test
    fun peopleWithoutTheJarsSayTheJarsCouldNotBeRead() {
        show(home = HomeState(loading = false, error = noSignal))
        there("Priya", "Jars in this group", "No signal. Try again when you're back online.")
        gone("No jars yet. Start the first one.")
        tap("Try again")
        assertEquals(listOf("retry"), taps)
    }

    @Test
    fun withNoSignalItSaysTheseAreTheLastOnesSeen() {
        show(both.copy(offline = true))
        there("No signal. Showing what you last saw.", "Priya")
    }

    @Test
    fun anOpenedJarSaysHowManyNotesThereAreToRead() {
        show(home = home(jar("a", "Late night worries").copy(openedAt = now - 1.hours, openedCount = 4)))
        there("Worries · Opened · 4 notes to read")
    }

    @Test
    fun theCodesCopyButtonSaysWhatItCopies() {
        show()
        rule.onNodeWithContentDescription("Copy invite code").assertExists()
    }

    @Test
    fun aRefusedDeleteSaysWhy() {
        show(notice = Notice(Msg.GROUP_HAS_NOTES))
        there("Its jars hold notes, so it can't be deleted.", "Leave group")
    }

    @Test
    fun aFailedRenameSaysSo() {
        show(notice = Notice(Msg.SOMETHING_WRONG))
        there("Something went wrong. Try again.")
    }

    private fun lines(text: String): TextLayoutResult {
        val out = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(out) }
        return out.single()
    }
    private fun assertNotCut(text: String) = assertFalse(lines(text).let { it.didOverflowHeight || it.isLineEllipsized(it.lineCount - 1) }, "$text is cut")

    private val oneWord = Member("u2", "Venkataphanindra", "")

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aLongOneWordNameStaysOnOneLineAndShowsWholeWhenTapped() {
        show(CircleState(listOf(asha, oneWord), loaded = true), me = "u1", circle = gang.copy(createdBy = "someone"))
        assertEquals(1, lines("Venkataphanindra").lineCount)
        assertTrue(lines("Venkataphanindra").isLineEllipsized(0))
        tap("Venkataphanindra")
        // The short one and, under the people, the whole one.
        assertEquals(2, rule.onAllNodesWithText("Venkataphanindra").fetchSemanticsNodes().size)
        rule.onAllNodesWithText("Venkataphanindra").onLast().performClick(); rule.waitForIdle()
        assertEquals(emptyList(), taps)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theMakersTapOnALongNameAsksWithTheWholeName() {
        show(CircleState(listOf(asha, oneWord), loaded = true))
        tap("Venkataphanindra")
        there("Remove Venkataphanindra from Sunday Gang?")
    }

    private val longName = "The very long weekend in Goa with us all"
    private val crowd = CircleState(listOf(asha, priya, Member("u3", "Rohan", ""), Member("u4", "Sana", ""), Member("u5", "Kiran", ""), Member("u6", "Meera", ""), Member("u7", "Dev", "")), loaded = true)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.5f)
    fun longNamesAreNotCutAtLargeText() {
        show(crowd, home(jar("a", longName)), circle = gang.copy(name = longName.reversed()))
        listOf(longName, longName.reversed(), "Worries · 3 of 5 added this week", "Priya", "Meera", "Sundays, 6 pm", "Start a jar for this group").forEach(::assertNotCut)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun everythingStaysReachableAtTheLargestText() {
        show(crowd, home(jar("a", longName)))
        listOf("Dev", "Invite", "Reminder", "Copy", "New code", "Rename", "Delete", "Leave group").forEach { rule.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        rule.onNodeWithText("Start a jar for this group").assertIsDisplayed()
        tap("Reminder")
        rule.onNodeWithText("Save reminder").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Cancel").performScrollTo().performClick()
        tap("Leave group")
        rule.onAllNodesWithText("Leave").onLast().performScrollTo().performClick()
        assertEquals(listOf("leave"), taps)
        assertEquals(1, lines("Reminder").lineCount, "the label is not broken in the middle of the word")
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aFullGroupFitsWithoutScrollingPastThePage() {
        show(CircleState(crowd.members.take(5), loaded = true), home(jar("a", "Late"), jar("b", "Songs for the drive"), jar("c", "Goa 2026")))
        listOf("Priya", "Kiran", "Invite").map { rule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top }.toSet().let { assertEquals(1, it.size, "five people and Invite share a row") }
        rule.onNodeWithText("Leave group").assertIsDisplayed()
    }
}
