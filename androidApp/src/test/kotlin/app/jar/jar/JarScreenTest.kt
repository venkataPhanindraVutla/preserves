package app.jar.jar

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.note.DropResult
import app.jar.note.NoteDraft
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertFalse
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toPixelMap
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
    private val private = Jar("j1", null, JarKind.Beauty, Visibility.Private)
    private val summary = JarSummary(12, 40, 9, false, Openings.next(now))

    private fun show(state: JarState, jar: Jar = state.jar) {
        rule.setContent { JarTheme { JarContent(state.copy(jar = jar), "u1", "Asha", {}, {}, {}, {}, {}, {}) } }
    }

    @Test
    fun noContentOfSealedNotesShown() {
        val mine = EditableNote("n1", "j1", now - 25.hours, body = "dear diary, my secret")
        show(JarState(private, summary = summary, now = now, editable = listOf(mine)))
        rule.onNodeWithText("12 notes inside").assertExists()
        rule.onNodeWithText("dear diary", substring = true).assertDoesNotExist()
    }

    @Test
    fun dropDisabledBeforeStart() {
        show(JarState(private, summary = summary, now = Openings.start - 1.hours, notStarted = true))
        rule.onNodeWithText("Add a note").assertIsNotEnabled()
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
    fun aNoteStillMineSaysWhichItIsOnOneLine() {
        val note = EditableNote("n1", "j1", now - 21.hours)
        val long = "The whole house\n smelled of rain, " + "and then some ".repeat(20)
        val rows = listOf(
            note.copy(body = long, photoPath = "p"), note.copy(id = "n2", photoPath = "p", voicePath = "v"), note.copy(id = "n3", voicePath = "v"),
            note.copy(id = "n4", linkUrl = "https://open.spotify.com/track/1", voicePath = "v"), note.copy(id = "n5", placeName = "Marine Drive", photoPath = "p"),
        )
        val refused = NoteDraft("d1", "j1", JarKind.Letters, now, "not taken", failed = DropResult.Invalid)
        show(JarState(private, summary = summary, now = now, editable = rows, refused = listOf(refused, refused.copy(id = "d2", body = " ", voiceFile = "v")), drafts = listOf(refused.copy(id = "d3", body = "on its way", failed = null))))
        there("Photo", "open.spotify.com/track/1", "Marine Drive", "not taken", "on its way", "Waiting to upload · Tap to edit")
        assertEquals(2, rule.onAllNodesWithText("Voice note").fetchSemanticsNodes().size)
        assertEquals(5, rule.onAllNodesWithText("Sealing in 3 h").fetchSemanticsNodes().size)
        assertEquals(2, rule.onAllNodesWithText("The jar couldn't take this note.").fetchSemanticsNodes().size)
        val words = rule.onNodeWithText("The whole house smelled of rain", substring = true).fetchSemanticsNode()
        val text = mutableListOf<androidx.compose.ui.text.TextLayoutResult>().also { words.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
        assertEquals(1, text.lineCount)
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
            JarKind.Letters to "Write to your future\u00a0self", JarKind.Songs to "The song of your week",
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

    private val circleJar = Jar("j3", "c1", JarKind.Beauty, Visibility.Circle, createdBy = "u2")
    private val gang = app.jar.circle.Circle("c1", "The Gang", "Q4M8T2", 7, kotlinx.datetime.LocalTime(18, 0))
    private fun showJar(jar: Jar, me: String = "u1", onShare: (String) -> Unit = {}, onRename: (String?) -> Unit = {}, onLeave: () -> Unit = {}, circle: app.jar.circle.Circle? = null) {
        rule.setContent { JarTheme { JarContent(JarState(jar, summary = summary, now = now), me, "Asha", {}, {}, {}, {}, {}, onShare, onRename = onRename, onLeave = onLeave, circle = circle) } }
    }

    private val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    @Test
    fun noJarMenuControl() {
        showJar(circleJar)
        rule.onNodeWithContentDescription("Jar menu").assertDoesNotExist()
    }

    @Test
    fun addANoteCallsOnDrop() {
        var dropped = false
        rule.setContent { JarTheme { JarContent(JarState(private, summary = summary, now = now), "u1", "Asha", {}, { dropped = true }, {}, {}, {}, {}) } }
        rule.onNodeWithText("Add a note").performClick()
        assertTrue(dropped)
    }

    @Test
    fun nonMakerHasNoRenameButton() {
        showJar(circleJar, circle = gang)
        rule.onNodeWithText("Invite").assertExists()
        rule.onNodeWithText("Rename").assertDoesNotExist()
        rule.onNodeWithText("Leave").assertExists()
    }

    @Test
    fun circleInviteWaitsForTheCircle() {
        showJar(circleJar)
        rule.onNodeWithText("Invite").assertDoesNotExist()
    }

    @Test
    fun makerCanRenameAndEmptyClears() {
        var renamed: String? = "unset"
        showJar(circleJar.copy(createdBy = "u1", name = "Old"), onRename = { renamed = it })
        rule.onNodeWithText("Rename").performScrollTo().performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("")
        rule.onNodeWithText("Save").performClick()
        assertEquals(null, renamed)
    }

    @Test
    fun makerRenamesToANewName() {
        var renamed: String? = "unset"
        showJar(circleJar.copy(createdBy = "u1"), onRename = { renamed = it })
        rule.onNodeWithText("Rename").performScrollTo().performClick()
        rule.onNode(hasSetTextAction()).performTextInput("Goa trip")
        rule.onNodeWithText("Save").performClick()
        assertEquals("Goa trip", renamed)
    }

    @Test
    fun cancelClosesTheRenameSheet() {
        showJar(circleJar.copy(createdBy = "u1"))
        rule.onNodeWithText("Rename").performScrollTo().performClick()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithText("Save").assertDoesNotExist()
    }

    @Test
    fun aDuoWithOnlyMeInItIsDeletedNotLeft() {
        showJar(Jar("j9", null, JarKind.Beauty, Visibility.Duo, code = "ABC123", createdBy = "u1", memberCount = 1, leaveDeletes = true))
        rule.onNodeWithText("Leave").assertDoesNotExist()
        rule.onNodeWithText("Delete").performScrollTo().performClick()
        rule.onNodeWithText("Only you are in it. The jar and its notes go for good.").assertExists()
    }

    private val me = Member("u1", "Asha", "🦊")
    private val friend = Member("u2", "Bo", "🐻")
    private fun duoLeave(readers: List<Member>, memberCount: Int = 0, chip: String = "Leave") {
        // Opened outside Home: leaveDeletes is the default false.
        val duo = Jar("j9", null, JarKind.Beauty, Visibility.Duo, code = "ABC123", createdBy = "u1", memberCount = memberCount, leaveDeletes = false)
        rule.setContent { JarTheme { JarContent(JarState(duo, readers = readers, summary = summary, now = now), "u1", "Asha", {}, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText(chip).performScrollTo().performClick()
    }

    @Test
    fun duoMakerSeesRename() {
        val duo = Jar("j2", null, JarKind.Beauty, Visibility.Duo, code = "ABC123", createdBy = "u1", memberCount = 2)
        show(JarState(duo, readers = listOf(me, friend), summary = summary, now = now))
        rule.onNodeWithText("Rename").assertExists()
    }

    @Test
    fun backClosesAnOpenSheetNotTheJar() {
        var enabled = false
        var back: () -> Unit = {}
        rule.setContent { JarTheme { JarContent(JarState(circleJar.copy(createdBy = "u1"), summary = summary, now = now), "u1", "Asha", {}, {}, {}, {}, {}, {}, backHandler = { e, b -> SideEffect { enabled = e; back = b } }) } }
        assertEquals(false, enabled)
        rule.onNodeWithText("Rename").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(true, enabled)
        rule.onNodeWithText("Save").assertExists()
        rule.runOnIdle { back() }
        rule.onNodeWithText("Save").assertDoesNotExist()
        assertEquals(false, enabled)
    }

    @Test
    fun duoLeaveSaysJarGoesWhenReadersAreJustMe() {
        duoLeave(listOf(me), chip = "Delete")
        rule.onNodeWithText("Delete this jar?").assertExists()
        rule.onNodeWithText("Only you are in it. The jar and its notes go for good.").assertExists()
    }

    @Test
    fun duoLeaveSaysNotesStayWhenFriendIsIn() {
        duoLeave(listOf(me, friend))
        rule.onNodeWithText("Your sealed notes stay for the others to read on 31 December.").assertExists()
    }

    @Test
    fun duoLeaveIsCautiousWhileReadersLoad() {
        duoLeave(emptyList())
        rule.onNodeWithText("If you're the only one in it, the jar and its notes go for good.").assertExists()
    }

    @Test
    fun leaveConfirmationCopyDependsOnVisibility() {
        showJar(circleJar)
        rule.onNodeWithText("Leave").performScrollTo().performClick()
        rule.onNodeWithText("Your sealed notes stay for the others to read on 31 December.").assertExists()
    }

    @Test
    fun aPersonalJarNeverListsPeople() {
        jar(loaded(private, 3, Streak("u1", "Asha", "", true, 3), Streak("u2", "Priya", "", true, 1)).copy(summary = summary.copy(myNotes = 3, totalNotes = 4)), circle = null)
        there("3 notes inside")
        gone("You", "Priya", "4 notes inside", "People who left")
    }

    @Test
    fun aJarThatHasOpenedBeforeIsNotWaitingForItsFirstNote() {
        rule.setContent { JarTheme { JarContent(loaded(circleJar, 0, Streak("u1", "Asha", "", false, 0)).copy(now = now), "u1", "Asha", {}, {}, {}, {}, {}, {}, circle = gang, openedBefore = true) } }
        there("No notes inside", "No notes")
        gone("No notes inside yet", "No notes yet", "Sealed until it opens")
    }

    @Test
    fun aNoteStillMineHasItsOwnEditAndDelete() {
        val note = EditableNote("n1", "j1", now - 21.hours)
        rule.setContent { JarTheme { JarContent(JarState(private, summary = summary, now = now, editable = listOf(note)), "u1", "Asha", {}, {}, { taps += "edit ${it.id}" }, { taps += "delete ${it.id}" }, {}, {}) } }
        rule.onNodeWithContentDescription("Edit note").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Delete note").performScrollTo().performClick()
        assertEquals(listOf("edit n1", "delete n1"), taps)
    }

    @Test
    fun aNoteIsNoLongerOfferedOnceItsJarOpens() {
        var at by mutableStateOf(now)
        val note = EditableNote("n1", "j1", now - 1.hours, opensAt = now + 2.hours)
        rule.setContent { JarTheme { JarContent(JarState(private, summary = summary, now = at, editable = listOf(note)), "u1", "Asha", {}, {}, {}, {}, {}, {}) } }
        there("Sealing in 2 h")
        at = now + 2.hours; rule.waitForIdle()
        rule.onNodeWithText("Sealing in", substring = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Edit note").assertDoesNotExist()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w393dp-h873dp-xhdpi")
    fun notesAlreadyInsideAreNotDroppedInWhenTheJarLoads() {
        rule.mainClock.autoAdvance = false
        var shown by mutableStateOf(JarState(circleJar, now = now))
        rule.setContent { JarTheme { JarContent(shown, "u1", "Asha", {}, {}, {}, {}, {}, {}, circle = gang) } }
        rule.mainClock.advanceTimeBy(500)
        shown = loaded(circleJar, 6, *five.toTypedArray()).copy(now = now); rule.mainClock.advanceTimeBy(200)
        val art = rule.onNodeWithContentDescription("A sealed glass jar holding 6 notes")
        fun pixels() = art.captureToImage().toPixelMap().buffer.toList()
        val first = pixels()
        rule.mainClock.advanceTimeBy(400)
        assertEquals(true, first == pixels(), "the jar moved")
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.5f)
    fun aFailedFirstLoadKeepsTryAgainInViewAtLargeText() {
        var shown by mutableStateOf(circleJar.copy(name = "Late night worries", createdBy = "u1"))
        rule.setContent { JarTheme { JarContent(JarState(shown, now = now, loadError = Notice(Msg.NO_SIGNAL)), "u1", "Asha", {}, {}, {}, {}, {}, {}, circle = gang) } }
        fun inView() = rule.onNodeWithText("Try again").let { assertEquals(it.fetchSemanticsNode().size.height.toFloat(), it.fetchSemanticsNode().boundsInRoot.height, 1f) }
        inView()
        shown = waiting; rule.waitForIdle()
        inView()
    }

    @Test
    fun aPersonalJarIsDeletedAfterAWarning() {
        var left = false
        showJar(private, onLeave = { left = true })
        rule.onNodeWithText("Leave").assertDoesNotExist()
        rule.onNodeWithText("Delete").performScrollTo().performClick()
        rule.onNodeWithText("Delete this jar?").assertExists()
        rule.onNodeWithText("Only you are in it. The jar and its notes go for good.").assertExists()
        rule.onNodeWithText("Delete jar").performClick()
        assertTrue(left)
    }

    @Test
    fun circleJarInviteSharesTheCircleLink() {
        var shared = ""
        val circle = app.jar.circle.Circle("c1", "The Gang", "Q4M8T2", 7, kotlinx.datetime.LocalTime(18, 0))
        rule.setContent { JarTheme { JarContent(JarState(circleJar, summary = summary, now = now), "u1", "Asha", {}, {}, {}, {}, {}, { shared = it }, circle = circle) } }
        rule.onNodeWithText("Invite").performScrollTo().performClick()
        assertEquals("Join The Gang on Preserves. Our jars open on 31 December, 8 pm. https://venkataphanindravutla.github.io/preserves/p/?c=Q4M8T2&from=Asha&name=The%20Gang", shared)
    }

    private val longName = "The very long weekend in Goa with us all" // 40, the most a name can be
    private val five = listOf("Priya" to 4, "Asha" to 3, "Rohan" to 2, "Kiran" to 1, "Sana" to 0)
        .mapIndexed { i, (n, c) -> Streak(if (n == "Asha") "u1" else "p$i", n, "", c > 0, c) }
    private val waiting = Jar("j2", null, JarKind.Letters, Visibility.Duo, code = "K7M2QP", createdBy = "u1", memberCount = 1)
    private val taps = mutableListOf<String>()

    /** The jar with everything tapped written to [taps]. */
    private fun jar(state: JarState, circle: app.jar.circle.Circle? = gang, partner: String? = null) = rule.setContent {
        JarTheme {
            JarContent(
                state.copy(now = now), "u1", "Asha", {}, { taps += "note" }, {}, {}, {}, { taps += it }, circle = circle,
                partner = partner, onRetry = { taps += "retry" },
            )
        }
    }
    private fun loaded(jar: Jar, total: Int, vararg people: Streak) =
        JarState(jar, readers = people.map { Member(it.userId, it.displayName, "") }, summary = summary.copy(myNotes = people.firstOrNull { it.userId == "u1" }?.notes ?: total, totalNotes = total), streaks = people.toList())
    private fun there(vararg texts: String) = texts.forEach { rule.onNodeWithText(it).assertExists() }
    private fun gone(vararg texts: String) = texts.forEach { rule.onNodeWithText(it).assertDoesNotExist() }
    private fun top(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    @Test
    fun theTitleIsTheNameElseTheKind() {
        var name by mutableStateOf<String?>("Goa trip")
        rule.setContent { JarTheme { JarContent(JarState(circleJar.copy(name = name), now = now), "u1", "Asha", {}, {}, {}, {}, {}, {}, circle = gang) } }
        rule.onAllNodes(heading).onFirst().assertTextEquals("Goa trip")
        there("Beauty · The Gang · opens 31 December, 8 pm")
        name = null
        rule.waitForIdle()
        rule.onAllNodes(heading).onFirst().assertTextEquals("Beauty")
        there("The Gang · opens 31 December, 8 pm")
    }

    @Test
    fun theLineUnderTheTitleSaysWhoItIsWith() {
        var shown by mutableStateOf(JarState(private.copy(name = "Mine"), now = now))
        rule.setContent { JarTheme { JarContent(shown, "u1", "Asha", {}, {}, {}, {}, {}, {}) } }
        there("Beauty · just me · opens 31 December, 8 pm")
        shown = JarState(private, now = now); rule.waitForIdle()
        there("Just me · opens 31 December, 8 pm")
        shown = JarState(waiting.copy(name = "Letters to us"), now = now); rule.waitForIdle()
        there("Letters · one friend · opens 31 December, 8 pm")
        shown = JarState(waiting.copy(memberCount = 2), readers = listOf(me, friend), now = now); rule.waitForIdle()
        there("With Bo · opens 31 December, 8 pm")
        // A group not read yet is left out, not shown as the kind twice.
        shown = JarState(circleJar, now = now); rule.waitForIdle()
        there("Opens 31 December, 8 pm")
    }

    @Test
    fun theCardCountsEachPersonsNotesMeFirst() {
        jar(loaded(circleJar, 10, *five.toTypedArray()))
        there("10 notes inside", "Sealed until it opens", "3 notes", "4 notes", "2 notes", "1 note", "No notes yet")
        gone("Asha")
        val order = listOf("You", "Priya", "Rohan", "Kiran", "Sana")
        assertEquals(order, order.sortedBy(::top))
    }

    @Test
    fun notesByPeopleWhoLeftMakeTheNumbersAddUp() {
        jar(loaded(circleJar, 15, *five.toTypedArray()))
        there("15 notes inside", "People who left", "5 notes")
        // Unclipped: both may be below the fold.
        val (left, sana) = listOf("People who left", "Sana").map { rule.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertTrue(left > sana)
    }

    @Test
    fun nobodyIsSaidToHaveLeftWhenTheRowsAddUp() {
        jar(loaded(circleJar, 10, *five.toTypedArray()))
        gone("People who left")
    }

    @Test
    fun myFirstNoteInAGroupOfOneReadsPlainly() {
        jar(loaded(circleJar, 1, Streak("u1", "Asha", "", true, 1)))
        there("1 note inside", "You", "1 note")
        rule.onNodeWithText("of 1", substring = true).assertDoesNotExist()
    }

    @Test
    fun anEmptyPersonalJarSaysItIsEmptyAndListsNobody() {
        jar(loaded(private, 0), circle = null)
        there("No notes inside yet", "Sealed until it opens")
        gone("You", "No notes yet", "Invite")
    }

    @Test
    fun waitingForAFriendIsOneLineOfSmallTextWithItsInvite() {
        jar(loaded(waiting, 1, Streak("u1", "Asha", "", true, 1)))
        there("Your friend hasn't joined. Code K7M2QP", "You can start before they join", "Your friend", "Not joined yet", "You", "1 note")
        gone("Waiting for your friend", "Invite again", "Sealed until it opens")
        rule.onNodeWithText("Invite").performScrollTo().performClick()
        assertEquals(listOf("Fill a Letters jar with me. It's sealed till 31 December, 8 pm, then we read each other's notes. https://venkataphanindravutla.github.io/preserves/p/?j=K7M2QP&from=Asha&kind=letters"), taps)
    }

    @Test
    fun nothingOnAWaitingJarIsLargerThanATitle() {
        jar(loaded(waiting.copy(name = "Letters to us"), 1, Streak("u1", "Asha", "", true, 1)))
        val sizes = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().map { n ->
            val out = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action!!(out)
            out.single().layoutInput.let { it.text.text to maxOf(it.style.fontSize.value, it.text.spanStyles.maxOfOrNull { s -> s.item.fontSize.takeIf { z -> z.isSp }?.value ?: 0f } ?: 0f) }
        }
        assertTrue(sizes.size > 8, "only ${sizes.size} texts were measured")
        assertEquals(emptyList(), sizes.filter { it.second > 30f })
        assertEquals(14f, sizes.first { it.first.startsWith("Your friend hasn't joined") }.second)
    }

    @Test
    fun aFriendWhoJustJoinedIsNotWaitedForThoughHomeStillSaysSo() {
        jar(loaded(waiting, 2, Streak("u1", "Asha", "", true, 1), Streak("u2", "Bo", "", true, 1)))
        there("With Bo · opens 31 December, 8 pm", "Sealed until it opens")
        gone("Not joined yet", "Invite")
    }

    @Test
    fun aFullDuoWhoseFriendIsGoneOffersNoInvite() {
        jar(loaded(waiting.copy(memberCount = 2), 1, Streak("u1", "Asha", "", true, 1)))
        gone("Not joined yet", "Invite")
        rule.onNodeWithText("K7M2QP", substring = true).assertDoesNotExist()
        there("Delete") // only I am left in it
    }

    @Test
    fun theFriendHomeKnowsIsNamedBeforeTheJarLoads() {
        rule.mainClock.autoAdvance = false // placeholders breathe without end
        jar(JarState(waiting.copy(memberCount = 2)), partner = "Priya")
        there("With Priya · opens 31 December, 8 pm")
        gone("Not joined yet", "Invite")
    }

    @Test
    fun theMakerOfAnyJarCanRenameItAndOnlyAGroupJarHasTheInviteChip() {
        var shown by mutableStateOf(circleJar.copy(createdBy = "u1"))
        rule.setContent { JarTheme { JarContent(loaded(shown, 1).copy(now = now), "u1", "Asha", {}, {}, {}, {}, {}, {}, circle = gang.takeIf { shown.circleId != null }) } }
        there("Invite", "Rename", "Leave")
        shown = private.copy(createdBy = "u1"); rule.waitForIdle()
        there("Rename", "Delete"); gone("Invite", "Leave")
        shown = waiting.copy(memberCount = 2); rule.waitForIdle()
        there("Rename", "Leave"); gone("Invite", "Delete") // nobody knows yet who is in it
        shown = private.copy(createdBy = null); rule.waitForIdle()
        there("Delete"); gone("Rename")
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w393dp-h873dp-xhdpi")
    fun theChipsAreOneRowOfSmallPillsInFullTargets() {
        jar(loaded(circleJar.copy(createdBy = "u1"), 10, *five.toTypedArray()))
        listOf("Invite", "Rename", "Leave").forEach { rule.onNodeWithText(it).assertHeightIsEqualTo(48.dp) }
        assertEquals(1, listOf("Invite", "Rename", "Leave").map(::top).toSet().size)
        rule.onNodeWithText("Add a note").assertHeightIsEqualTo(52.dp)
    }

    @Test
    fun whileLoadingWhatIsKnownShowsAndTheRestIsPlaceholders() {
        rule.mainClock.autoAdvance = false // placeholders breathe without end
        jar(JarState(circleJar.copy(name = "Late night worries", createdBy = "u1")))
        there("Late night worries", "Beauty · The Gang · opens 31 December, 8 pm", "Invite", "Rename", "Leave", "Add a note")
        rule.onNodeWithContentDescription("A sealed glass jar").assertExists()
        rule.onNodeWithContentDescription("Loading who has added notes").assertExists()
        gone("No notes inside yet", "Sealed until it opens", "Try again")
    }

    @Test
    fun aFailedFirstLoadSaysSoAndTriesAgain() {
        jar(JarState(circleJar.copy(name = "Late night worries"), loadError = Notice(Msg.NO_SIGNAL)))
        rule.onNodeWithContentDescription("Loading who has added notes").assertDoesNotExist()
        there("Late night worries", "No signal. Try again when you're back online.", "Add a note")
        rule.onNodeWithText("Try again").performScrollTo().performClick()
        assertEquals(listOf("retry"), taps)
    }

    @Test
    fun aLaterFailureKeepsTheCountsThatWereLoaded() {
        jar(loaded(circleJar, 10, *five.toTypedArray()).copy(loadError = Notice(Msg.NO_SIGNAL)))
        there("10 notes inside", "No signal. Try again when you're back online.", "Try again")
    }

    @Test
    fun aLettersJarWithAFriendAsksForALetterToThem() {
        jar(loaded(waiting, 1, Streak("u1", "Asha", "", true, 1)))
        there("Something you'd write to them")
    }

    private fun lines(text: String): TextLayoutResult {
        val out = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(out) }
        return out.single()
    }
    private fun assertNotCut(text: String) = assertFalse(lines(text).let { it.didOverflowHeight || it.isLineEllipsized(it.lineCount - 1) }, "$text is cut")

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.5f)
    fun aFortyLetterNameIsNotCutAtLargeText() {
        jar(loaded(circleJar.copy(name = longName), 10, *five.toTypedArray()), circle = gang.copy(name = "Sunday Gang of old school friends"))
        listOf(longName, "Beauty · Sunday Gang of old school friends · opens 31 December, 8 pm", "Sealed until it opens", "No notes yet", "Add a note").forEach(::assertNotCut)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun everythingStaysReachableAtTheLargestText() {
        jar(loaded(waiting.copy(name = longName), 1, Streak("u1", "Asha", "", true, 1)))
        listOf("Rename", "Delete", "Invite", "Not joined yet").forEach { rule.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        rule.onNodeWithText("Add a note").assertIsDisplayed().performClick()
        rule.onNodeWithText("Rename").performScrollTo().performClick()
        rule.onNodeWithText("Save").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(listOf("note"), taps)
    }
}
