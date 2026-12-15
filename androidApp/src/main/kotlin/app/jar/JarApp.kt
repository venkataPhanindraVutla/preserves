package app.jar

import android.app.Application
import app.jar.backend.createBackend
import app.jar.seal.Openings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.time.Instant

/** Owns the one backend (and so the one sign-in session) that the screens and the upload worker share. */
class JarApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val backend by lazy { createBackend(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY, scope, PrefsStore(this)) }

    // Before any screen or worker runs: a check build moves the notes start for everything at once.
    override fun onCreate() {
        super.onCreate()
        Openings.useStart(BuildConfig.JAR_START.takeIf { it.isNotBlank() }?.let { Instant.parse(it) })
    }
}
