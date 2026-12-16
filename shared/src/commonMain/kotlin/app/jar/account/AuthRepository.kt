package app.jar.account

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.status.SessionSource
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlin.time.Clock
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Duration.Companion.seconds

interface AuthRepository {
    val signedInUserId: StateFlow<String?>
    /** Returns once a stored session is loaded (or found missing), [signedInUserId] reflects it and requests can use it. */
    suspend fun awaitLoaded()
    /** Returns once it is known who is signed in on this phone, if anyone; requests may have to wait longer ([awaitLoaded]). */
    suspend fun awaitUser() = awaitLoaded()
    suspend fun sendEmailCode(email: String)
    suspend fun verifyEmailCode(email: String, code: String)
    suspend fun signInWithGoogleIdToken(idToken: String, rawNonce: String)
    suspend fun signOut()
    suspend fun myProfile(): Profile
    suspend fun updateProfile(p: Profile)
    /** Deletes the account on the server and signs out here. Orphaned storage folders are cleaned up by a nightly job. */
    suspend fun deleteAccount()
}

class SupabaseAuthRepository(private val client: SupabaseClient, scope: CoroutineScope) : AuthRepository {
    private val auth = client.auth

    private val userId = MutableStateFlow<String?>(null)
    private val loaded = MutableStateFlow(false)
    override val signedInUserId: StateFlow<String?> = userId.asStateFlow()

    init {
        scope.launch {
            auth.sessionStatus.collect {
                // Also reported each time Android puts the app in the background: still signed in, so keep the last id. At a cold start
                // it lasts until an old token is renewed, for ever with no signal: whose session it is, is on the phone already.
                if (it is SessionStatus.Initializing) {
                    if (!loaded.value) auth.sessionManager.loadSessionOrNull()?.user?.id?.let { id -> userId.value = id; loaded.value = true }
                    return@collect
                }
                // A stored session whose refresh failed (no signal) still counts as signed in: read it from storage,
                // since currentSessionOrNull() is null in that state.
                userId.value = when (it) {
                    is SessionStatus.Authenticated -> it.session.user?.id
                    is SessionStatus.RefreshFailure -> auth.sessionManager.loadSessionOrNull()?.user?.id
                    else -> null
                }
                // Only after the id is in place: awaitLoaded must never hand out the starting null.
                loaded.value = true
            }
        }
    }

    private fun uid() = auth.currentUserOrNull()?.id ?: auth.currentSessionOrNull()?.user?.id
        ?: throw AuthFailure(AuthFailure.Reason.OTHER)

    override suspend fun awaitUser() { loaded.first { it } }

    override suspend fun awaitLoaded() {
        awaitUser()
        // Android drops the session in the background and reads it back on return.
        if (settled(1.seconds)) return
        // Not back yet. A token with time left is good for requests while the library renews it, which no signal can hold up.
        val stored = auth.sessionManager.loadSessionOrNull()
        if (stored != null && stored.expiresAt > Clock.System.now() + 30.seconds) return use(stored)
        // With nobody returning (an upload after the app was left) nothing renews it. Asking again would cut off a renewal on its way.
        if (!auth.isAutoRefreshRunning) auth.loadFromStorage()
        settled(15.seconds)
    }

    private suspend fun settled(wait: Duration) = withTimeoutOrNull(wait) { auth.sessionStatus.first { it !is SessionStatus.Initializing } } != null

    @OptIn(SupabaseInternal::class)
    private suspend fun use(stored: UserSession) {
        auth.setSessionStatus(SessionStatus.Authenticated(stored, SessionSource.Storage))
        // Renewed in that very moment: it was stored before it was reported, so the last one stored is the one to use.
        auth.sessionManager.loadSessionOrNull()?.takeIf { it.accessToken != stored.accessToken }?.let { use(it) }
    }

    /** Before every request: it goes out as the person signed in here, or not at all, never as nobody. */
    suspend fun ready() {
        awaitLoaded()
        if (userId.value != null && auth.currentAccessTokenOrNull() == null) throw IOException("the session can't be renewed yet")
    }

    override suspend fun sendEmailCode(email: String) = mapped {
        auth.signInWith(OTP) {
            this.email = normaliseEmail(email)
            createUser = true
        }
    }

    override suspend fun verifyEmailCode(email: String, code: String) = mapped {
        auth.verifyEmailOtp(OtpType.Email.EMAIL, email = normaliseEmail(email), token = code)
        Unit
    }

    override suspend fun signInWithGoogleIdToken(idToken: String, rawNonce: String) = mapped {
        auth.signInWith(IDToken) {
            this.idToken = idToken
            provider = Google
            nonce = rawNonce
        }
    }

    override suspend fun signOut() = mapped { auth.signOut() }

    override suspend fun myProfile(): Profile = mapped {
        ready()
        client.from("profiles").select { filter { eq("id", uid()) } }.decodeSingle<Profile>()
    }

    // Only the two columns the database lets a user change.
    override suspend fun updateProfile(p: Profile) = mapped {
        ready()
        client.from("profiles").update(buildJsonObject {
            put("display_name", p.displayName)
            put("avatar", p.avatar)
        }) { filter { eq("id", uid()) } }
        Unit
    }

    override suspend fun deleteAccount() = mapped {
        ready()
        client.postgrest.rpc("delete_account")
        auth.signOut()
    }
}

internal suspend fun <T> mapped(block: suspend () -> T): T = try {
    block()
} catch (e: AuthFailure) {
    throw e
} catch (e: AuthRestException) {
    throw AuthFailure(
        when (e.errorCode) {
            AuthErrorCode.OtpExpired -> AuthFailure.Reason.WRONG_OR_EXPIRED_CODE
            AuthErrorCode.OverEmailSendRateLimit, AuthErrorCode.OverRequestRateLimit -> AuthFailure.Reason.RATE_LIMITED
            else -> if (e.statusCode == 429) AuthFailure.Reason.RATE_LIMITED else AuthFailure.Reason.OTHER
        }, e,
    )
} catch (e: HttpRequestException) {
    throw AuthFailure(AuthFailure.Reason.NETWORK, e)
} catch (e: IOException) {
    throw AuthFailure(AuthFailure.Reason.NETWORK, e)
} catch (e: RestException) {
    throw AuthFailure(if (e.statusCode == 429) AuthFailure.Reason.RATE_LIMITED else AuthFailure.Reason.OTHER, e)
}
