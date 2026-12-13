package app.jar.backend

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.HttpClientEngine

/** [engine] and [persistSession] = false are for tests: no network, nothing written to disk. */
fun createSupabase(url: String, anonKey: String, engine: HttpClientEngine? = null, persistSession: Boolean = true): SupabaseClient =
    createSupabaseClient(supabaseUrl = url, supabaseKey = anonKey) {
        if (engine != null) httpEngine = engine
        install(Auth) {
            if (!persistSession) {
                sessionManager = MemorySessionManager()
                codeVerifierCache = MemoryCodeVerifierCache()
                alwaysAutoRefresh = false
                enableLifecycleCallbacks = false
            }
        }
        install(Postgrest)
        install(Storage)
    }

/** The production wiring for the platform shells, so they need no Supabase types of their own. */
fun createAuthRepository(url: String, anonKey: String, scope: kotlinx.coroutines.CoroutineScope): app.jar.account.AuthRepository =
    app.jar.account.SupabaseAuthRepository(createSupabase(url, anonKey), scope)
