package app.jar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.jar.account.googleIdToken
import app.jar.backend.createAuthRepository

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val graph = AppGraph(
            auth = createAuthRepository(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY, lifecycleScope),
            store = PrefsStore(applicationContext),
            googleIdToken = { googleIdToken(this, BuildConfig.GOOGLE_WEB_CLIENT_ID) },
        )
        setContent { App(graph) }
    }
}
