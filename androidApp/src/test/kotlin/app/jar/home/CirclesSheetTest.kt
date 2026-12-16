package app.jar.home

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import app.jar.circle.Circle
import app.jar.circle.CircleRepository
import app.jar.circle.CirclesModel
import app.jar.circle.Member
import app.jar.circle.StubCircles
import app.jar.circle.StubJars
import app.jar.ui.theme.JarTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CirclesSheetTest {
    @get:Rule val rule = createComposeRule()
    private val mine = Circle("c1", "Sunday Gang", "X7K2Q9", 7, LocalTime(18, 0), "u1")
    private val theirs = Circle("c2", "College lot", "ZZ9988", 7, LocalTime(18, 0), "u2")

    private val opened = mutableListOf<String>()

    private fun show(repo: CircleRepository, prefill: String? = null, jars: Map<String, Int> = emptyMap()) {
        val model = CirclesModel(repo, StubJars(), CoroutineScope(Dispatchers.Unconfined))
        rule.setContent { JarTheme { CirclesSheet(model, jars, prefill, { opened += it.name }, {}, {}) } }
    }

    private fun people(n: Int) = List(n) { Member("u$it", "P$it", "") }

    @Test
    fun eachGroupIsOneRowWithItsPeopleAndJarsThatOpensIt() {
        show(StubCircles().apply { circles = listOf(mine, theirs, mine.copy("c3", "New one")); membersOf = mapOf("c1" to people(5), "c2" to people(1)) }, jars = mapOf("c1" to 3, "c2" to 1))
        listOf("5 people · 3 jars", "Only you · 1 jar", "No jars yet").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithText("College lot").performClick()
        assertEquals(listOf("College lot"), opened)
    }

    @Test
    fun managingAGroupIsNotInTheSheet() {
        show(StubCircles().apply { circles = listOf(mine) })
        listOf("Invite", "Rename", "People", "New code", "Delete", "Leave").forEach { rule.onNodeWithText(it).assertDoesNotExist() }
        rule.onNodeWithContentDescription("More for Sunday Gang").assertDoesNotExist()
    }

    @Test
    fun withNoGroupsItSaysHowToGetOne() {
        show(StubCircles())
        rule.onNodeWithText("No group yet. Start one, or join a friend's with their code.").assertExists()
    }

    @Test
    fun theFirstLoadShowsPlaceholdersNotNoGroups() {
        rule.mainClock.autoAdvance = false // placeholders breathe without end
        show(object : CircleRepository by StubCircles() { override suspend fun mine(): List<Circle> = awaitCancellation() })
        rule.onNodeWithContentDescription("Loading your groups").assertExists()
        rule.onNodeWithText("No group yet. Start one, or join a friend's with their code.").assertDoesNotExist()
        rule.onNodeWithText("Start a group").assertExists()
    }

    @Test
    fun aFailedFirstLoadSaysSoAndTriesAgain() {
        var up = false
        val repo = StubCircles().apply { circles = listOf(mine) }
        show(object : CircleRepository by repo { override suspend fun mine() = if (up) repo.mine() else error("no signal") })
        rule.onNodeWithText("Something went wrong. Try again.").assertExists()
        rule.onNodeWithText("No group yet. Start one, or join a friend's with their code.").assertDoesNotExist()
        up = true
        rule.onNodeWithText("Try again").performClick()
        rule.onNodeWithText("Sunday Gang").assertExists()
    }

    @Test
    fun startingAGroupAsksItsNameThenClosesTheField() {
        show(StubCircles())
        rule.onNodeWithText("Start a group").performClick()
        rule.onNodeWithText("Start group").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithContentDescription("Group name").performTextInput("Goa people")
        rule.onNodeWithText("Start group").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Start group").assertDoesNotExist()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun nothingIsCutAtTheLargestText() {
        show(StubCircles().apply { circles = listOf(mine.copy(name = "The very long weekend in Goa with us all")) })
        listOf("The very long weekend in Goa with us all", "Start a group", "Join with a code").forEach { text ->
            val out = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(text, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(out) }
            assertFalse(out.single().let { it.didOverflowHeight || it.isLineEllipsized(it.lineCount - 1) }, "$text is cut")
        }
    }

    @Test
    fun joinByCodeFromLinkWaitsForTap() {
        val repo = StubCircles()
        show(repo, prefill = "AB12CD")
        rule.waitForIdle()
        assertEquals(emptyList<String>(), repo.joined)
        rule.onNodeWithText("Join group").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf("AB12CD"), repo.joined)
    }

    @Test
    fun joinFlowCleansTheCode() {
        val repo = StubCircles()
        show(repo)
        rule.onNodeWithText("Join with a code").performClick()
        rule.onNodeWithText("Join group").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithContentDescription("Group code").performScrollTo().performTextInput(" ab12cd ")
        rule.onNodeWithText("Join group").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf("AB12CD"), repo.joined)
    }
}
