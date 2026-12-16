package app.jar.account

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private class ScriptedAuth : AuthRepository {
    override val signedInUserId = MutableStateFlow<String?>("u1")
    var failUpdate: Exception? = null
    var failDelete: Exception? = null
    val updates = mutableListOf<Profile>()
    var deletes = 0
    override suspend fun awaitLoaded() {}
    override suspend fun sendEmailCode(email: String) {}
    override suspend fun verifyEmailCode(email: String, code: String) {}
    override suspend fun signInWithGoogleIdToken(idToken: String, rawNonce: String) {}
    override suspend fun signOut() { signedInUserId.value = null }
    override suspend fun myProfile() = Profile("u1", "Asha")
    override suspend fun updateProfile(p: Profile) { failUpdate?.let { throw it }; updates += p }
    override suspend fun deleteAccount() { deletes++; failDelete?.let { throw it }; signedInUserId.value = null }
}

class ProfileModelTest {
    private val repo = ScriptedAuth()

    @Test
    fun aFailedSaveIsStillSaidWhenTheSlowFirstReadLands() = runTest {
        val read = CompletableDeferred<Profile>()
        val slow = object : AuthRepository by repo {
            override suspend fun myProfile() = read.await()
            override suspend fun updateProfile(p: Profile) = throw AuthFailure(AuthFailure.Reason.NETWORK)
        }
        val m = ProfileModel(slow, this); runCurrent()
        m.save("Asha", "🫙"); runCurrent()
        read.complete(Profile("u1", "Asha")); advanceUntilIdle()
        assertEquals(Msg.NO_SIGNAL, m.state.value.error?.msg)
    }

    @Test
    fun blankNameIsNotSaved() = runTest {
        val m = ProfileModel(repo, this); advanceUntilIdle()
        m.save("   ", "🫙"); advanceUntilIdle()
        assertTrue(repo.updates.isEmpty())
    }

    @Test
    fun savedNameIsTrimmed() = runTest {
        val m = ProfileModel(repo, this); advanceUntilIdle()
        var done = false
        m.save(" Asha ", "🦊") { done = true }; advanceUntilIdle()
        assertEquals(listOf(Profile("u1", "Asha", "🦊")), repo.updates)
        assertTrue(done)
    }

    @Test
    fun saveFailureShowsNotice() = runTest {
        repo.failUpdate = AuthFailure(AuthFailure.Reason.NETWORK)
        val m = ProfileModel(repo, this); advanceUntilIdle()
        var done = false
        m.save("Asha", "🫙") { done = true }; advanceUntilIdle()
        assertEquals(Msg.NO_SIGNAL, m.state.value.error?.msg)
        assertTrue(!m.state.value.saving && !done)
    }

    @Test
    fun deleteCallsRepositoryOnce() = runTest {
        val m = ProfileModel(repo, this); advanceUntilIdle()
        m.deleteAccount(); advanceUntilIdle()
        assertEquals(1, repo.deletes)
        assertEquals(null, repo.signedInUserId.value)
    }

    @Test
    fun deleteFailureShowsNoticeAndStaysSignedIn() = runTest {
        repo.failDelete = AuthFailure(AuthFailure.Reason.NETWORK)
        val m = ProfileModel(repo, this); advanceUntilIdle()
        m.deleteAccount(); advanceUntilIdle()
        assertEquals(Msg.NO_SIGNAL, assertNotNull(m.state.value.error).msg)
        assertEquals("u1", repo.signedInUserId.value)
    }

    @Test
    fun deleteAccountWipesDrafts() = runTest {
        val drafts = app.jar.FakeDrafts().apply { drafts["d1"] = app.jar.note.NoteDraft("d1", "j1", app.jar.note.JarKind.Beauty, kotlin.time.Instant.fromEpochSeconds(0)) }
        var cancelled = 0
        val m = ProfileModel(repo, this, drafts = drafts, cancelUpload = { cancelled++ }); advanceUntilIdle()
        m.deleteAccount(); advanceUntilIdle()
        assertTrue(drafts.drafts.isEmpty())
        assertEquals(1, cancelled)
    }

    @Test
    fun failedDeleteKeepsDrafts() = runTest {
        repo.failDelete = AuthFailure(AuthFailure.Reason.NETWORK)
        val drafts = app.jar.FakeDrafts().apply { drafts["d1"] = app.jar.note.NoteDraft("d1", "j1", app.jar.note.JarKind.Beauty, kotlin.time.Instant.fromEpochSeconds(0)) }
        val m = ProfileModel(repo, this, drafts = drafts); advanceUntilIdle()
        m.deleteAccount(); advanceUntilIdle()
        assertEquals(setOf("d1"), drafts.drafts.keys)
    }
}
