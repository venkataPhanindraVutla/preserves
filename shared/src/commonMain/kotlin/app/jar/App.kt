package app.jar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.account.AuthRepository
import app.jar.account.Destination
import app.jar.account.FirstRunScreen
import app.jar.account.KeyValueStore
import app.jar.account.ProfileModel
import app.jar.account.ProfileScreen
import app.jar.account.SessionGate
import app.jar.account.SignInModel
import app.jar.account.SignInScreen
import app.jar.ui.theme.JarTheme
import kotlin.time.Clock

/** What the platform supplies: the auth repository, a small key-value store, and Google's sign-in sheet. */
class AppGraph(
    val auth: AuthRepository,
    val store: KeyValueStore,
    val googleIdToken: suspend () -> Pair<String, String>?,
)

/**
 * Session-driven navigation: the gate picks sign-in, first run or home.
 * Home is the profile screen until the circle and jar screens land.
 */
@Composable
fun App(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val gate = remember { SessionGate(graph.auth, graph.store, scope) }
    val destination by gate.destination.collectAsStateWithLifecycle()
    JarTheme {
        when (destination) {
            Destination.LOADING -> Unit
            Destination.SIGN_IN -> SignInScreen(remember { SignInModel(graph.auth, scope, graph.store) { Clock.System.now().toEpochMilliseconds() } }, graph.googleIdToken)
            Destination.FIRST_RUN -> FirstRunScreen(remember { ProfileModel(graph.auth, scope) }, onSaved = gate::refresh)
            Destination.HOME -> ProfileScreen(remember { ProfileModel(graph.auth, scope, gate.cachedProfile()) }, onBack = {})
        }
    }
}
