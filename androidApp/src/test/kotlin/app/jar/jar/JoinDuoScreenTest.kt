package app.jar.jar

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.circle.CirclesState
import app.jar.note.JarKind
import app.jar.ui.theme.JarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JoinDuoScreenTest {
    @get:Rule val rule = createComposeRule()
    private val now = Instant.fromEpochSeconds(1_800_000_000)

    @Test
    fun fullShowsMessage() {
        rule.setContent { JarTheme { JoinDuoContent(Invite.Duo("ABC123", "Priya", JarKind.Beauty), CirclesState(error = Notice(Msg.JAR_FULL)), now, {}, {}) } }
        rule.onNodeWithText("This jar already has two people").assertExists()
        rule.onNodeWithText("Join the jar").assertDoesNotExist()
    }

    @Test
    fun namesWhoInvitedYou() {
        rule.setContent { JarTheme { JoinDuoContent(Invite.Duo("ABC123", "Priya", JarKind.Beauty), CirclesState(), now, {}, {}) } }
        rule.onNodeWithText("Priya wants to fill a jar with you", substring = true).assertExists()
        rule.onNodeWithText("Join the jar").assertExists()
    }

    @Test
    fun typedCodeGetsGenericCopy() {
        rule.setContent { JarTheme { JoinDuoContent(Invite.Duo("ABC123"), CirclesState(), now, {}, {}) } }
        rule.onNodeWithText("You've been invited to a duo jar", substring = true).assertExists()
    }
}
