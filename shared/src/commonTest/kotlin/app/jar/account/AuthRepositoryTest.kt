package app.jar.account

import app.jar.MockSupabase
import app.jar.json
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
