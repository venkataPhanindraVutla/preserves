package app.jar.account

import app.jar.FakeAuth
import app.jar.MapStore
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SignInModelTest {
    private val repo = FakeAuth()
    private var now = 1_000L

    @Test
    fun emailIsTrimmedAndLowercased() = runTest {
        val m = SignInModel(repo, this) { now }
        m.sendCode(" Asha@Example.com"); advanceUntilIdle()
        assertEquals(listOf("asha@example.com"), repo.sentCodes)
        assertEquals("asha@example.com", assertIs<SignInState.CodeSent>(m.state.value).email)
    }

    @Test
    fun invalidEmailStaysOnEnterEmail() = runTest {
        val m = SignInModel(repo, this) { now }
        m.sendCode("asha@"); advanceUntilIdle()
        assertEquals(Msg.ENTER_FULL_EMAIL, assertIs<SignInState.EnterEmail>(m.state.value).error?.msg)
        assertTrue(repo.sentCodes.isEmpty())
    }

    @Test
    fun resendLockedFor30s() = runTest {
        val m = SignInModel(repo, this) { now }
        m.sendCode("asha@example.com"); advanceUntilIdle()
        now = 30_999; m.resend(); advanceUntilIdle()
        assertEquals(1, repo.sentCodes.size)
        now = 31_000; m.resend(); advanceUntilIdle()
        assertEquals(2, repo.sentCodes.size)
    }

    @Test
    fun rightCodeSignsIn() = runTest {
        val m = SignInModel(repo, this) { now }
        m.sendCode("asha@example.com"); advanceUntilIdle()
        m.verify("48291503"); advanceUntilIdle()
        assertEquals(SignInState.SignedIn, m.state.value)
    }

    @Test
    fun codeStepSurvivesRestart() = runTest {
        val store = MapStore()
        SignInModel(repo, this, store) { now }.sendCode("asha@example.com"); advanceUntilIdle()
        val s = assertIs<SignInState.CodeSent>(SignInModel(repo, this, store) { now }.state.value)
        assertEquals("asha@example.com", s.email)
    }

    @Test
    fun unexpectedErrorShowsNoticeAndClearsSending() = runTest {
        repo.failSend = IllegalStateException("boom")
        val m = SignInModel(repo, this) { now }
        m.sendCode("asha@example.com"); advanceUntilIdle()
        val s = assertIs<SignInState.EnterEmail>(m.state.value)
        assertEquals(Msg.SOMETHING_WRONG, s.error?.msg)
        assertEquals(false, s.sending)
    }
}
