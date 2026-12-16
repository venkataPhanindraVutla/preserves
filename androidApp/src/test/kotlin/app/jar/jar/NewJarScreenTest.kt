package app.jar.jar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.jar.account.KeyValueStore
import app.jar.circle.Circle
import app.jar.circle.HomeCache
import app.jar.circle.Member
import app.jar.circle.StubCircles
import app.jar.circle.StubJars
import app.jar.seal.Openings
import app.jar.ui.theme.JarTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.days

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h873dp")
class NewJarScreenTest {
    @get:Rule val rule = createComposeRule()
    private val gang = Circle("c1", "Sunday Gang", "CODE", 7, LocalTime(18, 0))
    private val college = Circle("c2", "College", "CODE2", 7, LocalTime(18, 0))
    private val me = Member("u1", "Venkat", "🫙")
    private val priya = Member("u2", "Priya", "🫙")
    private val jars = StubJars()
    private val people = StubCircles().apply { membersOf = mapOf("c1" to listOf(me, priya), "c2" to listOf(me)) }
    private val opened = mutableListOf<String>()
    private var groupsStarted = 0
    private val noStore = object : KeyValueStore {
        override fun get(key: String): String? = null
        override fun put(key: String, value: String) {}
        override fun remove(key: String) {}
    }

    private fun show(groups: List<Circle> = listOf(gang, college), start: Circle? = null, bars: Int = 0) {
        val model = NewJarModel(start, groups, "u1", jars, people, HomeCache(noStore, "u1"), CoroutineScope(Dispatchers.Unconfined))
        rule.setContent { Box(Modifier.padding(vertical = bars.dp)) { JarTheme { NewJarScreen(model, Openings.start - 1.days, { opened += it }, { groupsStarted++ }, {}) } } }
    }

    private fun name(text: String) = rule.onNode(hasSetTextAction()).performTextInput(text)
    private fun pick(text: String) = rule.onNodeWithText(text).performScrollTo().performClick()

    @Test
    fun theButtonSaysWhatIsMissing() {
        show()
        rule.onNodeWithText("Name it and pick who it is with").assertIsDisplayed()
        pick("Sunday Gang")
        rule.onNodeWithText("Name it to start").assertIsDisplayed()
        name("Goa 2026")
        rule.onNodeWithText("Start Goa 2026").assertIsEnabled().performClick()
        rule.waitForIdle()
        assertEquals(listOf("c1/beauty/circle/Goa 2026"), jars.created)
        assertEquals(listOf("j1"), opened)
    }

    /** The missing part is on screen again, nothing was sent, and the keyboard's field has let go. */
    @Test
    @Config(qualifiers = "w360dp-h400dp")
    fun tappingTheUnreadyButtonLeadsToWhatIsMissing() {
        show()
        rule.onNodeWithText("Just for me").performScrollTo()
        rule.onNodeWithText("Name").assertIsNotDisplayed()
        rule.onNodeWithText("Name it and pick who it is with").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Name").assertIsDisplayed()
        name("Goa")
        rule.onNodeWithText("Just for me").performScrollTo()
        rule.onNodeWithText("Pick who it is with").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Who is it with?").assertIsDisplayed()
        rule.onNodeWithText("Sunday Gang").assertIsDisplayed()
        rule.onNode(hasSetTextAction()).assertIsNotFocused()
        assertEquals(emptyList(), jars.created)
    }

    /** Any jar holds anything, so there is nothing to choose. */
    @Test
    fun itNeverAsksWhatGoesIn() {
        show()
        listOf("What goes in?", "Beauty", "Songs").forEach { rule.onNodeWithText(it).assertDoesNotExist() }
    }

    @Test
    fun aFailedStartIsAnnounced() {
        jars.fails = true
        show(start = gang); name("Goa")
        rule.onNodeWithText("Start Goa").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Something went wrong. Try again.").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun everyChipIsAtLeast48Wide() {
        people.membersOf = mapOf("c1" to listOf(me, priya.copy(displayName = "Al")))
        show(); pick("For two")
        rule.onNodeWithText("Al").performScrollTo().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun everyGroupIsListedWithOneFriendAndJustMe() {
        show()
        rule.onNodeWithText("Sunday Gang").assertIsNotSelected()
        rule.onNodeWithText("2 people").assertExists()
        pick("Sunday Gang")
        rule.onNodeWithText("2 people. Anyone in the group can start a jar.").assertExists()
        rule.onNodeWithText("College").assertIsNotSelected()
        rule.onNodeWithText("Only you so far").assertExists()
        rule.onNodeWithText("For two").assertIsNotSelected()
        rule.onNodeWithText("Just for me").assertIsNotSelected()
        rule.onNodeWithText("Start a group").assertDoesNotExist()
    }

    @Test
    fun theGroupItWasOpenedFromIsPicked() {
        show(start = college)
        rule.onNodeWithText("College").assertIsSelected()
        name("Exams")
        rule.onNodeWithText("Start Exams").performClick(); rule.waitForIdle()
        assertEquals(listOf("c2/beauty/circle/Exams"), jars.created)
    }

    @Test
    fun oneFriendShowsGroupMatesAndSendALink() {
        show()
        rule.onNodeWithText("Send a link").assertDoesNotExist()
        pick("For two")
        rule.onNodeWithText("Send a link").assertIsSelected()
        name("Us")
        rule.onNodeWithText("Priya").performScrollTo().performClick()
        rule.onNodeWithText("Start Us").performClick(); rule.waitForIdle()
        assertEquals(listOf("duo/beauty/u2/Us"), jars.created)
        assertEquals(listOf("j2"), opened)
    }

    @Test
    fun justMeSendsNoGroup() {
        show(start = gang)
        pick("Just for me"); name("Diary")
        rule.onNodeWithText("Start Diary").performClick(); rule.waitForIdle()
        assertEquals(listOf("null/beauty/private/Diary"), jars.created)
    }

    @Test
    fun theSignedLineFollowsTheChoice() {
        show()
        rule.onNodeWithText("until 31 December", substring = true).assertDoesNotExist() // nobody is picked yet
        pick("Sunday Gang")
        rule.onNodeWithText("Everyone signs what they add. Nobody reads it until 31 December, 8 pm.").assertExists()
        pick("For two")
        rule.onNodeWithText("You both sign what you add. Neither of you reads it until 31 December, 8 pm.").assertExists()
        pick("Just for me")
        rule.onNodeWithText("Only you ever read it, and not before 31 December, 8 pm.").assertExists()
    }

    @Test
    fun withNoGroupsThereAreTwoChoicesAndASmallLinkToStartOne() {
        show(groups = emptyList())
        rule.onNodeWithText("For two").assertIsNotSelected()
        rule.onNodeWithText("You and one person. You send them a link").assertExists()
        rule.onNodeWithText("Send a link").assertDoesNotExist()
        rule.onNodeWithText("Just for me").assertExists()
        pick("Start a group")
        assertEquals(1, groupsStarted)
    }

    private fun assertNotCut(text: String) {
        val out = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(out) }
        assertFalse(out.single().let { it.didOverflowHeight || it.isLineEllipsized(it.lineCount - 1) }, "$text is cut" + out.single().let { " w=${it.didOverflowWidth} h=${it.didOverflowHeight} size=${it.size} mp=${it.multiParagraph.width}x${it.multiParagraph.height} c=${it.layoutInput.constraints} lines=${it.lineCount}" })
    }

    private val longName = "The very long weekend in Goa with us all" // 40, the most a name can be

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.5f)
    fun aFortyLetterNameFitsTheButtonAtLargeText() {
        show(bars = 36)
        pick("Sunday Gang"); name(longName + " and more")
        assertNotCut("Start $longName")
        rule.onNodeWithText("Start $longName").assertIsDisplayed().performClick(); rule.waitForIdle()
        assertEquals(listOf("c1/beauty/circle/$longName"), jars.created)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun everyChoiceStaysReachableAtTheLargestText() {
        show(bars = 36)
        name(longName)
        listOf("Sunday Gang", "College", "For two", "Just for me").forEach {
            rule.onNodeWithText(it).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
            rule.onNodeWithText(it).assertIsSelected()
            assertNotCut(it)
        }
        rule.onNodeWithText("Start $longName").assertIsDisplayed()
    }
}
