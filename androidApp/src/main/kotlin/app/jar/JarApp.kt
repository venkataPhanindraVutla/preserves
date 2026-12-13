package app.jar

import android.app.Application
import app.jar.backend.createBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Owns the one backend (and so the one sign-in session) that the screens and the upload worker share. */
class JarApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val backend by lazy { createBackend(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY, scope) }
}
