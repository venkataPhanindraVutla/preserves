package app.jar.account

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import app.jar.ui.theme.JarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProfileScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun deleteNeedsTypedConfirm() {
        var deleted = 0
        rule.setContent {
            JarTheme {
                ProfileContent(
                    ProfileState(Profile("u1", "Asha")),
                    onSave = { _, _, _ -> }, onSignOut = {}, onDelete = { deleted++ },
                )
            }
        }
        rule.onNodeWithText("Delete my account").performScrollTo().performClick()
        rule.onNodeWithText("Delete forever").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Type DELETE to confirm").performTextInput("delete")
        rule.onNodeWithText("Delete forever").assertIsNotEnabled()
        assertEquals(0, deleted)
    }

    @Test
    fun typedDeleteEnablesTheButton() {
        var deleted = 0
        rule.setContent {
            JarTheme {
                ProfileContent(
                    ProfileState(Profile("u1", "Asha")),
                    onSave = { _, _, _ -> }, onSignOut = {}, onDelete = { deleted++ },
                )
            }
        }
        rule.onNodeWithText("Delete my account").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Type DELETE to confirm").performTextInput("DELETE")
        rule.onNodeWithText("Delete forever").performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, deleted)
    }

    @Test
    fun deletingAsksFirstAndCanBeLeft() {
        rule.setContent { JarTheme { ProfileContent(ProfileState(Profile("u1", "Asha")), { _, _, _ -> }, {}, {}) } }
        rule.onNodeWithText("Delete forever").assertDoesNotExist()
        rule.onNodeWithText("Delete my account").performScrollTo().performClick()
        rule.onNodeWithText("This removes your account and every memory you wrote. It can't be undone.").assertExists()
        rule.onNodeWithText("Keep my account").performScrollTo().performClick()
        rule.onNodeWithText("Delete forever").assertDoesNotExist()
    }

    /** The form stays until the server has the change, so a failed save loses nothing. */
    @Test
    fun aNewNameAndCharacterAreSavedTogetherThenTheFormCloses() {
        var saved: Pair<String, String>? = null
        var done: () -> Unit = {}
        rule.setContent { JarTheme { ProfileContent(ProfileState(Profile("u1", "Asha", "🐼")), { n, a, then -> saved = n to a; done = then }, {}, {}) } }
        rule.onNodeWithText("Change how you look").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Panda").performScrollTo().assertIsSelected()
        rule.onNodeWithContentDescription("Snail").performScrollTo().performClick()
        rule.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("Zoya")
        rule.onNodeWithText("Save").performClick()
        assertEquals("Zoya" to "🐌", saved)
        rule.onNodeWithText("Save").assertExists()
        rule.runOnIdle { done() }
        rule.onNodeWithText("Save").assertDoesNotExist()
    }

    @Test
    fun groupsInviteAndTabsAreHere() {
        val taps = mutableListOf<String>()
        rule.setContent { JarTheme { ProfileContent(ProfileState(Profile("u1", "Asha")), { _, _, _ -> }, { taps += "out" }, {}, { taps += it.name }, { taps += "groups" }, { taps += "code" }) } }
        listOf("Your groups", "I have an invite", "Sign out").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        listOf("Home", "Opened").forEach { rule.onNodeWithText(it).performClick() }
        assertEquals(listOf("groups", "code", "out", "Home", "Opened"), taps)
        rule.onNodeWithText("Gentle reminders").assertDoesNotExist() // in no group yet
    }

    @Test
    fun muteTogglePerCircle() {
        val muted = mutableListOf<Pair<String, Boolean>>()
        rule.setContent {
            JarTheme {
                ProfileContent(
                    ProfileState(Profile("u1", "Asha")), { _, _, _ -> }, {}, {},
                    circles = listOf(app.jar.circle.Circle("c1", "Home", "AAA", 7, kotlinx.datetime.LocalTime(18, 0))),
                    onMute = { id, m -> muted += id to m },
                )
            }
        }
        rule.onNodeWithText("Once a week for Home").performScrollTo().performClick()
        assertEquals(listOf("c1" to true), muted)
    }
}
