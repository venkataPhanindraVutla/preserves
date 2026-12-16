package app.jar.backend

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.resumable.MemoryResumableCache
import io.ktor.client.engine.HttpClientEngine

/** [engine] and [persistSession] = false are for tests: no network, nothing written to disk (session or upload cache). */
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
        install(Storage) {
            if (!persistSession) resumable { cache = MemoryResumableCache() }
        }
    }

/** The production wiring for the platform shells, so they need no Supabase types of their own. One client backs all four. */
class Backend(val auth: app.jar.account.AuthRepository, val circles: app.jar.circle.CircleRepository, val jars: app.jar.jar.JarRepository, val notes: app.jar.note.NoteRepository, val updates: app.jar.app.UpdateCheck)

fun createBackend(url: String, anonKey: String, scope: kotlinx.coroutines.CoroutineScope, store: app.jar.account.KeyValueStore): Backend {
    val client = createSupabase(url, anonKey)
    val auth = app.jar.account.SupabaseAuthRepository(client, scope)
    return Backend(auth, app.jar.circle.SupabaseCircleRepository(client, auth::ready), app.jar.jar.SupabaseJarRepository(client, auth::ready), app.jar.note.SupabaseNoteRepository(client, ready = auth::ready), app.jar.app.UpdateCheck(io.ktor.client.HttpClient(), store, kotlin.time.Clock.System))
}
