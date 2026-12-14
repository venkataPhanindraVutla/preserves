package app.jar.account

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.jar.ui.theme.JarTheme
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

    @Test
    fun firstScreenOffersGoogleAndEmail() {
        rule.setContent {
            JarTheme { SignInContent(SignInState.EnterEmail(), 0L, onGoogle = {}, onSendCode = {}, onVerify = {}, onResend = {}, onChangeEmail = {}) }
        }
        rule.onNodeWithText("Continue with Google").assertExists()
        rule.onNodeWithText("Email me an 8-digit code").assertExists()
        rule.onNodeWithText("No passwords to remember.").assertExists()
    }
}
