package app.jar.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import app.jar.ui.theme.JarTheme
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.robolectric.annotation.GraphicsMode

private class WrongCodeAuth : AuthRepository {
    override val signedInUserId = MutableStateFlow<String?>(null)
    override suspend fun awaitLoaded() {}
    override suspend fun sendEmailCode(email: String) {}
    override suspend fun verifyEmailCode(email: String, code: String) = throw AuthFailure(AuthFailure.Reason.WRONG_OR_EXPIRED_CODE)
    override suspend fun signInWithGoogleIdToken(idToken: String, rawNonce: String) {}
    override suspend fun signOut() {}
    override suspend fun myProfile() = Profile("u1", "Asha")
    override suspend fun updateProfile(p: Profile) {}
    override suspend fun deleteAccount() {}
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SignInScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun wrongCodeKeepsEmail() {
        val model = SignInModel(WrongCodeAuth(), CoroutineScope(Dispatchers.Unconfined), clock = { 0L })
        model.sendCode("Asha@Example.com")
        model.verify("12345678")
        val state = model.state.value
        assertIs<SignInState.CodeSent>(state)
        assertEquals("asha@example.com", state.email)
        rule.setContent {
            JarTheme { SignInContent(state, nowMillis = 0L, onGoogle = {}, onSendCode = {}, onVerify = {}, onResend = {}, onChangeEmail = {}) }
        }
        rule.onNodeWithText("asha@example.com", substring = true).assertExists()
        rule.onNodeWithText("That code didn't work. Check it or send a new one.").assertExists()
        rule.onNodeWithText("Sign in").assertIsNotEnabled() // the boxes are cleared, so there is nothing to send yet
    }

    private val invited = mutableListOf<Boolean>()
    private var state by mutableStateOf(SignInState.EnterEmail())
    private fun show() = rule.setContent {
        JarTheme { SignInContent(state, 0L, onGoogle = {}, onSendCode = {}, onVerify = {}, onResend = {}, onChangeEmail = {}, onHaveInvite = { invited += it }) }
    }
    private fun click(text: String) { rule.onNodeWithText(text).performClick(); rule.waitForIdle() }

    @Test
    fun welcomeComesFirstThenGoogleAndEmail() {
        show()
        rule.onNodeWithText("Every feeling deserves to be cherished.").assertExists()
        rule.onNodeWithText("Continue with Google").assertDoesNotExist()
        click("Begin your story")
        rule.onNodeWithText("Continue with Google").assertExists()
        rule.onNodeWithText("Email me an 8-digit code").assertExists()
        rule.onNodeWithContentDescription("Back").performClick()
        click("Sign in")
        rule.onNodeWithText("Continue with Google").assertExists()
        assertEquals(listOf(false, false), invited)
    }

    @Test
    fun anInviteIsRememberedForAfterSigningIn() {
        show(); click("I have an invite")
        rule.onNodeWithText("Sign in first, then add your code.").assertExists()
        assertEquals(listOf(true), invited)
    }

    @Test
    fun whyItFailedIsShownNotHiddenBehindTheWelcome() {
        state = SignInState.EnterEmail(Notice(Msg.NO_SIGNAL)); show()
        rule.onNodeWithText("No signal. Try again when you're back online.").assertExists()
        rule.onNode(hasSetTextAction()).assertExists()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun theWayInIsOnScreenAtTheLargestText() {
        show()
        listOf("Begin your story", "Sign in", "I have an invite").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun aTypedCodeIsWholeInItsBoxesAtTheLargestText() {
        rule.setContent {
            JarTheme { SignInContent(SignInState.CodeSent("asha@example.com", 0L), 0L, onGoogle = {}, onSendCode = {}, onVerify = {}, onResend = {}, onChangeEmail = {}) }
        }
        rule.onNode(hasSetTextAction()).performTextInput("8")
        val digit = mutableListOf<TextLayoutResult>()
        rule.onNode(hasText("8") and !hasSetTextAction(), useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(digit) }
        assertFalse(digit.single().didOverflowHeight)
        assertTrue(digit.single().run { multiParagraph.maxIntrinsicWidth <= layoutInput.constraints.maxWidth })
    }
}
