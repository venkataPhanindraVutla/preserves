package app.jar.account

import app.jar.FakeAuth
import app.jar.MapStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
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

    // supabase-kt reads the stored session a moment after the gate starts: a null before it has is not a sign-out.
    @Test
    fun aSessionStillBeingReadIsNotASignOut() = runTest {
        val store = MapStore()
        SessionGate(FakeAuth().apply { signedInUserId.value = "u1" }, store, backgroundScope); runCurrent() // caches the profile

        val read = CompletableDeferred<Unit>()
        val fake = FakeAuth().apply { failProfile = AuthFailure(AuthFailure.Reason.NETWORK) }
        val offline = object : AuthRepository by fake { override suspend fun awaitUser() = read.await() }
        val gate = SessionGate(offline, store, backgroundScope); runCurrent()
        assertEquals(Destination.LOADING, gate.destination.value)
        fake.signedInUserId.value = "u1"; read.complete(Unit); runCurrent()
        assertEquals(Destination.HOME, gate.destination.value)
        assertEquals("Asha", gate.cachedProfile()?.displayName)
    }

    @Test
    fun knowingWhoItIsIsEnoughForHome() = runTest {
        val store = MapStore()
        SessionGate(FakeAuth().apply { signedInUserId.value = "u1" }, store, backgroundScope); runCurrent() // caches the profile
        // No signal and an old token: a session fit for requests may never come.
        val fake = FakeAuth().apply { signedInUserId.value = "u1" }
        val auth = object : AuthRepository by fake {
            override suspend fun awaitUser() {}
            override suspend fun awaitLoaded() = awaitCancellation()
        }
        val gate = SessionGate(auth, store, backgroundScope); runCurrent()
        assertEquals(Destination.HOME, gate.destination.value)
    }

    @Test
    fun aRevokedSessionFoundAtLaunchDropsWhatWasCached() = runTest {
        val store = MapStore()
        SessionGate(FakeAuth().apply { signedInUserId.value = "u1" }, store, backgroundScope); runCurrent() // caches the profile
        app.jar.circle.HomeCache(store, "u1").saveHome(emptyList(), emptyList())
        val gate = SessionGate(FakeAuth(), store, backgroundScope); runCurrent()
        assertEquals(Destination.SIGN_IN, gate.destination.value)
        assertEquals(null, gate.cachedProfile())
        assertEquals(null, app.jar.circle.HomeCache(store, "u1").home())
    }

    @Test
    fun aSlowProfileDoesNotHoldUpSigningOut() = runTest {
        val store = MapStore(); val slow = CompletableDeferred<Unit>()
        val fake = FakeAuth().apply { signedInUserId.value = "u1" }
        val auth = object : AuthRepository by fake { override suspend fun myProfile(): Profile { slow.await(); return fake.profile } }
        val gate = SessionGate(auth, store, backgroundScope); runCurrent()
        gate.refresh(); runCurrent()
        fake.signOut(); runCurrent()
        assertEquals(Destination.SIGN_IN, gate.destination.value)
        slow.complete(Unit); runCurrent()
        assertEquals(Destination.SIGN_IN, gate.destination.value)
        assertEquals(null, gate.cachedProfile())
    }

    @Test
    fun aNewNameIsKeptAndShownAtOnce() = runTest {
        val store = MapStore(); val auth = FakeAuth().apply { signedInUserId.value = "u1" }
        val gate = SessionGate(auth, store, backgroundScope); runCurrent()
        val m = ProfileModel(auth, backgroundScope, gate.cachedProfile(), onSaved = gate::keep); runCurrent()
        m.save("Asha R", "x"); runCurrent()
        assertEquals("Asha R", gate.profile.value?.displayName)
        auth.failProfile = AuthFailure(AuthFailure.Reason.NETWORK)
        assertEquals("Asha R", SessionGate(auth, store, backgroundScope).profile.value?.displayName) // after a restart too
    }

    @Test
    fun aReturningUserSeesHomeWithoutWaitingForTheNetwork() = runTest {
        val store = MapStore()
        SessionGate(FakeAuth().apply { signedInUserId.value = "u1" }, store, backgroundScope); runCurrent() // caches the profile

        val fake = FakeAuth().apply { signedInUserId.value = "u1" }
        val slow = object : AuthRepository by fake { override suspend fun myProfile(): Profile { delay(5_000); return fake.profile } }
        val gate = SessionGate(slow, store, backgroundScope); runCurrent()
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
