package app.jar.account

import app.jar.FakeAuth
import app.jar.MapStore
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SessionGateTest {
    @Test
    fun signedOutGoesToSignIn() = runTest {
        val gate = SessionGate(FakeAuth(), MapStore(), backgroundScope)
        runCurrent()
        assertEquals(Destination.SIGN_IN, gate.destination.value)
    }

    @Test
    fun storedSessionSkipsSignInWhileOffline() = runTest {
        val store = MapStore()
        val online = FakeAuth().apply { signedInUserId.value = "u1" }
        SessionGate(online, store, backgroundScope); runCurrent() // caches the profile

        val offline = FakeAuth().apply {
            signedInUserId.value = "u1"
            failProfile = AuthFailure(AuthFailure.Reason.NETWORK)
        }
        val gate = SessionGate(offline, store, backgroundScope); runCurrent()
        assertEquals(Destination.HOME, gate.destination.value)
    }

    // supabase-kt reads the stored session a moment after the gate starts: a null before the real id is not a sign-out.
    @Test
    fun offlineLaunchKeepsCachedProfile() = runTest {
        val store = MapStore()
        SessionGate(FakeAuth().apply { signedInUserId.value = "u1" }, store, backgroundScope); runCurrent() // caches the profile

        val offline = FakeAuth().apply { failProfile = AuthFailure(AuthFailure.Reason.NETWORK) }
        val gate = SessionGate(offline, store, backgroundScope); runCurrent()
        offline.signedInUserId.value = "u1"; runCurrent()
        assertEquals(Destination.HOME, gate.destination.value)
    }

    @Test
    fun signOutDropsCachedProfile() = runTest {
        val store = MapStore()
        val auth = FakeAuth().apply { signedInUserId.value = "u1" }
        val gate = SessionGate(auth, store, backgroundScope); runCurrent()
        app.jar.circle.HomeCache(store, "u1").saveHome(emptyList(), emptyList())
        auth.signOut(); runCurrent()
        assertEquals(Destination.SIGN_IN, gate.destination.value)
        assertEquals(null, gate.cachedProfile())
        assertEquals(null, app.jar.circle.HomeCache(store, "u1").home())
    }

    @Test
    fun newUserGoesToFirstRun() = runTest {
        val repo = FakeAuth().apply { profile = profile.copy(displayName = ""); signedInUserId.value = "u1" }
        val gate = SessionGate(repo, MapStore(), backgroundScope); runCurrent()
        assertEquals(Destination.FIRST_RUN, gate.destination.value)
    }
}
