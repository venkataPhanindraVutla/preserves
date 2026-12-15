package app.jar.circle

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.jar.jar.Invite
import app.jar.seal.Openings
import app.jar.ui.theme.JarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JoinCircleScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun show(invite: Invite.Circle, onJoin: () -> Unit = {}, onNotNow: () -> Unit = {}) =
        rule.setContent { JarTheme { JoinCircleContent(invite, CirclesState(), Openings.start, onJoin, onNotNow) } }

    @Test
    fun namesWhoInvitedYouAndTheCircle() {
        show(Invite.Circle("Q4M8T2", "Priya", "The Gang"))
        rule.onNodeWithText("Priya invited you to The Gang", substring = true).assertExists()
        rule.onNodeWithText("On 31 December, 8 pm the jars open and you read each other's notes.").assertExists()
    }

    @Test
    fun withoutHintsTheCopyIsGeneric() {
        show(Invite.Circle("Q4M8T2"))
        rule.onNodeWithText("You've been invited to a circle", substring = true).assertExists()
    }

    @Test
    fun joinAndNotNowAreOffered() {
        var joined = false
        var notNow = false
        show(Invite.Circle("Q4M8T2"), { joined = true }, { notNow = true })
        rule.onNodeWithText("Join the circle").performClick()
        rule.onNodeWithText("Not now").performClick()
        assertTrue(joined && notNow)
    }
}
