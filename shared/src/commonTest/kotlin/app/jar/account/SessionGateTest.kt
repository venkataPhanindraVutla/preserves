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

    @Test
    fun newUserGoesToFirstRun() = runTest {
        val repo = FakeAuth().apply { profile = profile.copy(displayName = ""); signedInUserId.value = "u1" }
        val gate = SessionGate(repo, MapStore(), backgroundScope); runCurrent()
        assertEquals(Destination.FIRST_RUN, gate.destination.value)
    }
}
