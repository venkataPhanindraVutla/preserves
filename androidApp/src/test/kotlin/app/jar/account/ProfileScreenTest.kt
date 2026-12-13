package app.jar.account

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
                    onSave = { _, _ -> }, onSignOut = {}, onDelete = { deleted++ }, onBack = {},
                )
            }
        }
        rule.onNodeWithText("Delete account").performScrollTo().performClick()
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
                    onSave = { _, _ -> }, onSignOut = {}, onDelete = { deleted++ }, onBack = {},
                )
            }
        }
        rule.onNodeWithText("Delete account").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Type DELETE to confirm").performTextInput("DELETE")
        rule.onNodeWithText("Delete forever").performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, deleted)
    }

    @Test
    fun backHasADescription() {
        rule.setContent {
            JarTheme { ProfileContent(ProfileState(Profile("u1", "Asha")), { _, _ -> }, {}, {}, onBack = {}) }
        }
        rule.onNodeWithContentDescription("Back").assertExists()
    }

    @Test
    fun muteTogglePerCircle() {
        val muted = mutableListOf<Pair<String, Boolean>>()
        rule.setContent {
            JarTheme {
                ProfileContent(
                    ProfileState(Profile("u1", "Asha")), { _, _ -> }, {}, {}, onBack = {},
                    circles = listOf(app.jar.circle.Circle("c1", "Home", "AAA", 7, kotlinx.datetime.LocalTime(18, 0))),
                    onMute = { id, m -> muted += id to m },
                )
            }
        }
        rule.onNodeWithText("Remind me about Home").performScrollTo().performClick()
        assertEquals(listOf("c1" to true), muted)
    }
}
