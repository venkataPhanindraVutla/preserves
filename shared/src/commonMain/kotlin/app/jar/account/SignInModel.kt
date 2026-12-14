package app.jar.account

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private val EMAIL_RE = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
// Must match Supabase Auth → Email OTP length on the hosted project.
const val CODE_LENGTH = 8
private val CODE_RE = Regex("^[0-9]{$CODE_LENGTH}\$")

fun isValidEmail(email: String) = EMAIL_RE.matches(email)
fun isValidCode(code: String) = CODE_RE.matches(code)

sealed interface SignInState {
    data class EnterEmail(val error: Notice? = null, val sending: Boolean = false) : SignInState
    data class CodeSent(val email: String, val resendAvailableAtMillis: Long, val error: Notice? = null, val verifying: Boolean = false) : SignInState
    data object SignedIn : SignInState
}

class SignInModel(private val repo: AuthRepository, private val scope: CoroutineScope, private val store: KeyValueStore? = null, private val clock: () -> Long) {
    // The code step is kept in the store so it survives the app being closed while the user reads the email.
    private val _state = MutableStateFlow<SignInState>(
        store?.get(EMAIL)?.let { SignInState.CodeSent(it, store.get(RESEND_AT)?.toLongOrNull() ?: 0L) } ?: SignInState.EnterEmail(),
    )
    val state: StateFlow<SignInState> = _state.asStateFlow()

    private var current: SignInState
        get() = _state.value
        set(v) {
            _state.value = v
            if (v is SignInState.CodeSent) { store?.put(EMAIL, v.email); store?.put(RESEND_AT, v.resendAvailableAtMillis.toString()) }
            else { store?.remove(EMAIL); store?.remove(RESEND_AT) }
        }

    fun sendCode(raw: String) {
        val email = normaliseEmail(raw)
        if (!isValidEmail(email)) { current = SignInState.EnterEmail(Notice(Msg.ENTER_FULL_EMAIL)); return }
        current = SignInState.EnterEmail(sending = true)
        scope.launch {
            current = try {
                repo.sendEmailCode(email)
                SignInState.CodeSent(email, clock() + RESEND_LOCK_MS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SignInState.EnterEmail(e.notice())
            }
        }
    }

    fun resend() {
        val s = _state.value as? SignInState.CodeSent ?: return
        if (clock() < s.resendAvailableAtMillis) return
        current = s.copy(resendAvailableAtMillis = clock() + RESEND_LOCK_MS, error = null) // lock at once: no double sends
        scope.launch {
            try { repo.sendEmailCode(s.email) } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { update { it.copy(error = e.notice()) } }
        }
    }

    fun verify(code: String) {
        val s = _state.value as? SignInState.CodeSent ?: return
        if (!isValidCode(code) || s.verifying) return
        current = s.copy(verifying = true, error = null)
        scope.launch {
            try {
                repo.verifyEmailCode(s.email, code)
                current = SignInState.SignedIn
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                update { it.copy(error = e.notice(), verifying = false) }
            }
        }
    }

    /** Back from the code step to change the email. */
    fun changeEmail() { current = SignInState.EnterEmail() }

    fun googleToken(idToken: String, rawNonce: String) {
        scope.launch {
            current = try {
                repo.signInWithGoogleIdToken(idToken, rawNonce)
                SignInState.SignedIn
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SignInState.EnterEmail(e.notice())
            }
        }
    }

    /** Google's sheet failed for a reason other than the user backing out. */
    fun googleFailed() { current = SignInState.EnterEmail(Notice(Msg.SOMETHING_WRONG)) }

    private inline fun update(f: (SignInState.CodeSent) -> SignInState.CodeSent) {
        (_state.value as? SignInState.CodeSent)?.let { current = f(it) }
    }

    companion object {
        const val RESEND_LOCK_MS = 30_000L
        private const val EMAIL = "signin.email"
        private const val RESEND_AT = "signin.resendAt"
    }
}
