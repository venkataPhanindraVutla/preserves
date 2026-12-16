package app.jar.account

import app.jar.MockSupabase
import app.jar.circle.SupabaseCircleRepository
import app.jar.jar.SupabaseJarRepository
import app.jar.json
import app.jar.note.SupabaseNoteRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlin.test.assertFailsWith
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException

class AuthRepositoryTest {
    @Test
    fun awaitLoadedWaitsForTheUserId() = runTest {
        val client = MockSupabase { _, _ -> json("{}") }.client
        client.auth.awaitInitialization()
        client.auth.importSession(UserSession("access", "refresh", expiresIn = 3600, tokenType = "bearer", user = UserInfo(aud = "", id = "u1")), autoRefresh = false)
        val repo = SupabaseAuthRepository(client, backgroundScope)
        repo.awaitLoaded()
        assertEquals("u1", repo.signedInUserId.value)
    }

    /** On Android the library reports Initializing again each time the app goes to the background. */
    @OptIn(SupabaseInternal::class)
    @Test
    fun goingToTheBackgroundIsNotASignOut() = runTest {
        val client = MockSupabase { _, _ -> json("{}") }.client
        client.auth.awaitInitialization()
        client.auth.importSession(UserSession("access", "refresh", expiresIn = 3600, tokenType = "bearer", user = UserInfo(aud = "", id = "u1")), autoRefresh = false)
        val repo = SupabaseAuthRepository(client, backgroundScope)
        repo.awaitLoaded()
        client.auth.setSessionStatus(SessionStatus.Initializing)
        runCurrent()
        assertEquals("u1", repo.signedInUserId.value)
        client.auth.setSessionStatus(SessionStatus.NotAuthenticated(isSignOut = true))
        runCurrent()
        assertEquals(null, repo.signedInUserId.value)
    }

    /** A note's upload runs after the person has left the app, when the library has let go of the session. */
    @OptIn(SupabaseInternal::class)
    @Test
    fun awaitLoadedBringsTheSessionBackInTheBackground() = runTest {
        val client = MockSupabase { _, _ -> json("{}") }.client
        client.auth.awaitInitialization()
        client.auth.importSession(UserSession("access", "refresh", expiresIn = 3600, tokenType = "bearer", user = UserInfo(aud = "", id = "u1")), autoRefresh = false)
        val repo = SupabaseAuthRepository(client, backgroundScope)
        repo.awaitLoaded()
        client.auth.setSessionStatus(SessionStatus.Initializing)
        repo.awaitLoaded()
        assertEquals("access", client.auth.currentAccessTokenOrNull())
        assertEquals("u1", repo.signedInUserId.value)
    }

    // A token past 80% of its life: the library renews it before it reports the session at all.

    private val stored = UserSession("old", "refresh", expiresIn = 3600, tokenType = "bearer", user = UserInfo(aud = "", id = "u1"), expiresAt = Clock.System.now() + 5.minutes)
    private val renewed = """{"access_token":"new","refresh_token":"r2","expires_in":3600,"token_type":"bearer","user":{"aud":"","id":"u1"}}"""

    /** The app's client with [session] on the phone; each try at renewing it goes to [renew]. In real time, as the library has its own threads. */
    private fun phone(session: UserSession?, renew: suspend MockRequestHandleScope.() -> HttpResponseData, test: suspend CoroutineScope.(SupabaseClient, SupabaseAuthRepository, () -> Int) -> Unit) = runTest {
        withContext(Dispatchers.Default) {
            var tries = 0
            val client = createSupabaseClient("https://test.supabase.co", "anon") {
                httpEngine = MockEngine { tries++; renew() }
                install(Auth) { sessionManager = MemorySessionManager(session); codeVerifierCache = MemoryCodeVerifierCache(); enableLifecycleCallbacks = false }
            }
            val own = CoroutineScope(coroutineContext + Job())
            try { test(client, SupabaseAuthRepository(client, own)) { tries } } finally { own.cancel(); client.close() }
        }
    }
    private suspend fun SupabaseClient.token(t: String) = withTimeout(5.seconds) { auth.sessionStatus.first { it is SessionStatus.Authenticated && it.session.accessToken == t } }

    @Test
    fun aSlowRenewalDoesNotKeepTheAppWaitingAndIsNotCutOff() {
        val gate = CompletableDeferred<Unit>()
        phone(stored, { gate.await(); json(renewed) }) { client, repo, tries ->
            repo.awaitLoaded()
            assertEquals("old", client.auth.currentAccessTokenOrNull())
            assertEquals("u1", repo.signedInUserId.value)
            gate.complete(Unit); client.token("new")
            repo.awaitLoaded()
            assertEquals("new", client.auth.currentAccessTokenOrNull())
            assertEquals(1, tries())
        }
    }

    @Test
    fun withNoSignalTheTokenIsUsedUntilItRunsOut() = phone(stored, { throw IOException("no signal") }) { client, repo, _ ->
        withTimeout(900.milliseconds) { repo.awaitUser() } // who it is needs no network
        assertEquals("u1", repo.signedInUserId.value)
        repo.ready()
        assertEquals("old", client.auth.currentAccessTokenOrNull())
    }

    /** The upload worker, after the app was left: nothing renews the session by itself any more. */
    @OptIn(SupabaseInternal::class)
    @Test
    fun theWorkerRenewsATokenThatRanOutBeforeItsRequests() = phone(null, { delay(1500); json(renewed) }) { client, repo, _ ->
        client.auth.awaitInitialization()
        client.auth.importSession(stored, autoRefresh = false); repo.awaitLoaded()
        client.auth.sessionManager.saveSession(stored.copy(expiresAt = Clock.System.now() - 1.minutes))
        client.auth.setSessionStatus(SessionStatus.Initializing)
        repo.ready()
        assertEquals("new", client.auth.currentAccessTokenOrNull())
    }

    @Test
    fun aRequestNeverGoesOutAsNobody() = phone(stored.copy(expiresAt = Clock.System.now() - 1.minutes), { throw IOException("no signal") }) { _, repo, _ ->
        assertFailsWith<IOException> { repo.ready() }
        assertEquals("u1", repo.signedInUserId.value) // no signal is not signed out
    }

    @Test
    fun everyRepositoryWaitsForTheSessionBeforeItAsks() = runTest {
        val mock = MockSupabase { _, _ -> json("[]") }
        val ready: suspend () -> Unit = { throw IOException("not yet") }
        assertFailsWith<IOException> { SupabaseJarRepository(mock.client, ready).mine() }
        assertFailsWith<IOException> { SupabaseCircleRepository(mock.client, ready).mine() }
        assertFailsWith<IOException> { SupabaseNoteRepository(mock.client, ready = ready).removeMedia("photos", "p") }
        assertEquals(emptyList(), mock.calls)
    }

    @Test
    fun aSessionTheServerRefusesIsSignedOut() = phone(stored, { json("""{"error_code":"refresh_token_not_found","msg":"Invalid Refresh Token"}""", HttpStatusCode.BadRequest) }) { _, repo, _ ->
        repo.awaitUser()
        withTimeout(5.seconds) { repo.signedInUserId.first { it == null } }
        repo.ready() // signed out is an answer too
    }
}
