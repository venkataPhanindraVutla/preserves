package app.jar.account

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface AuthRepository {
    val signedInUserId: StateFlow<String?>
    /** Returns once a stored session has been loaded (or found missing) and [signedInUserId] reflects it. */
    suspend fun awaitLoaded()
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
                // A stored session whose refresh failed (no signal) still counts as signed in: read it from storage,
                // since currentSessionOrNull() is null in that state.
                userId.value = when (it) {
                    is SessionStatus.Authenticated -> it.session.user?.id
                    is SessionStatus.RefreshFailure -> auth.sessionManager.loadSessionOrNull()?.user?.id
                    else -> null
                }
                // Only after the id is in place: awaitLoaded must never hand out the starting null.
                if (it !is SessionStatus.Initializing) loaded.value = true
            }
        }
    }

    private fun uid() = auth.currentUserOrNull()?.id ?: auth.currentSessionOrNull()?.user?.id
        ?: throw AuthFailure(AuthFailure.Reason.OTHER)

    override suspend fun awaitLoaded() { loaded.first { it } }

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
        client.from("profiles").select { filter { eq("id", uid()) } }.decodeSingle<Profile>()
    }

    // Only the two columns the database lets a user change.
    override suspend fun updateProfile(p: Profile) = mapped {
        client.from("profiles").update(buildJsonObject {
            put("display_name", p.displayName)
            put("avatar", p.avatar)
        }) { filter { eq("id", uid()) } }
        Unit
    }

    override suspend fun deleteAccount() = mapped {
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
} catch (e: RestException) {
    throw AuthFailure(if (e.statusCode == 429) AuthFailure.Reason.RATE_LIMITED else AuthFailure.Reason.OTHER, e)
}
