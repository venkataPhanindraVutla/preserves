package app.jar.home

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.jar.circle.Circle
import app.jar.circle.CircleHasNotes
import app.jar.circle.CirclesModel
import app.jar.circle.StubCircles
import app.jar.circle.StubJars
import app.jar.ui.theme.JarTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CirclesSheetTest {
    @get:Rule val rule = createComposeRule()
    private val mine = Circle("c1", "Sunday Gang", "X7K2Q9", 7, LocalTime(18, 0), "u1")
    private val theirs = Circle("c2", "College lot", "ZZ9988", 7, LocalTime(18, 0), "u2")

    private fun show(repo: StubCircles, prefill: String? = null) {
        val model = CirclesModel(repo, StubJars(), CoroutineScope(Dispatchers.Unconfined))
        rule.setContent { JarTheme { CirclesSheet(model, "u1", emptyMap(), prefill, {}, {}, {}, {}) } }
    }

    @Test
    fun deleteBlockedByNotesSaysSoAndOffersLeave() {
        val repo = StubCircles().apply { circles = listOf(mine); deleteError = CircleHasNotes() }
        show(repo)
        rule.onNodeWithText("Delete").performScrollTo().performClick()
        rule.onNodeWithText("Delete circle").performScrollTo().performClick()
        rule.onNodeWithText("Its jars hold notes, so it can't be deleted.").assertExists()
        rule.onNodeWithText("Leave").assertExists()
    }

    @Test
    fun makerSeesRenameButMembersDoNot() {
        show(StubCircles().apply { circles = listOf(theirs) })
        rule.onNodeWithText("College lot").assertExists()
        rule.onNodeWithText("Rename").assertDoesNotExist()
        rule.onNodeWithText("Invite").assertExists()
        rule.onNodeWithContentDescription("More for College lot").assertExists()
    }

    @Test
    fun makerRowHasTheManageActions() {
        show(StubCircles().apply { circles = listOf(mine) })
        listOf("Invite", "Rename", "People", "New code", "Delete").forEach { rule.onNodeWithText(it).assertExists() }
    }

    @Test
    fun newCodeAsksBeforeRotating() {
        val repo = StubCircles().apply { circles = listOf(mine) }
        show(repo)
        rule.onNodeWithText("New code").performScrollTo().performClick()
        rule.onNodeWithText("Old invite links stop working.").assertExists()
        assertEquals(0, repo.newCodes)
        rule.onNodeWithText("Make new code").performScrollTo().performClick()
        assertEquals(1, repo.newCodes)
    }

    @Test
    fun joinByCodeFromLinkWaitsForTap() {
        val repo = StubCircles()
        show(repo, prefill = "AB12CD")
        rule.waitForIdle()
        assertEquals(emptyList<String>(), repo.joined)
        rule.onNodeWithText("Join circle").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf("AB12CD"), repo.joined)
    }

    @Test
    fun joinFlowCleansTheCode() {
        val repo = StubCircles()
        show(repo)
        rule.onNodeWithText("Join with a code").performClick()
        rule.onNodeWithText("Join circle").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithContentDescription("Circle code").performScrollTo().performTextInput(" ab12cd ")
        rule.onNodeWithText("Join circle").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf("AB12CD"), repo.joined)
    }
}
