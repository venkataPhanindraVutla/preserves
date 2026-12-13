package app.jar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.jar.nav.Route
import app.jar.nav.rememberBackStack
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import app.jar.circle.Circle
import app.jar.circle.CircleModel
import app.jar.circle.CircleScreen
import app.jar.circle.CircleRepository
import app.jar.circle.CirclesModel
import app.jar.circle.CirclesScreen
import app.jar.circle.Member
import app.jar.jar.Invite
import app.jar.jar.Jar
import app.jar.jar.JarRepository
import app.jar.jar.JoinDuoScreen
import app.jar.jar.NewJarModel
import app.jar.jar.NewJarScreen
import app.jar.jar.JarModel
import app.jar.jar.JarScreen
import app.jar.note.DraftStore
import app.jar.note.NoteDraft
import app.jar.note.NoteRepository
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CalmShapes
import app.jar.ui.theme.JarDims
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.back
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.stringResource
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

/**
 * What the platform supplies: the repositories, a small key-value store, Google's sign-in sheet, the share sheet,
 * and the invite link the app was opened with (cleared once handled).
 */
class AppGraph(
    val auth: AuthRepository,
    val store: KeyValueStore,
    val googleIdToken: suspend () -> Pair<String, String>?,
    val circles: CircleRepository,
    val jars: JarRepository,
    val notes: NoteRepository,
    /** The phone's unsent notes; Task 10 supplies the real store, until then none are ever waiting. */
    val drafts: DraftStore = NoDrafts,
    val share: (String) -> Unit,
    val invite: MutableStateFlow<Invite?> = MutableStateFlow(null),
    /** The platform back gesture; a no-op where there is none. */
    val backHandler: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> },
)

private object NoDrafts : DraftStore {
    override suspend fun save(d: NoteDraft) = Unit
    override suspend fun all() = emptyList<NoteDraft>()
    override suspend fun remove(id: String) = Unit
    override suspend fun readFile(name: String) = ByteArray(0)
}

/** Session-driven navigation: the gate picks sign-in, first run or home; home is the circles list. */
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
            Destination.HOME -> Home(graph, gate, scope)
        }
    }
}

@Composable
private fun Home(graph: AppGraph, gate: SessionGate, scope: CoroutineScope) {
    val stack = rememberBackStack()
    // A circle link only fills the join field: nothing joins until the user taps Join.
    var prefill by rememberSaveable { mutableStateOf<String?>(null) }
    val circles = remember { CirclesModel(graph.circles, graph.jars, scope) }
    val me = graph.auth.signedInUserId.value
    val myName = remember { gate.cachedProfile()?.displayName.orEmpty() }
    val now = remember { Clock.System.now() }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    graph.backHandler(stack.size > 1) { pop() }
    LaunchedEffect(stack.size) { if (stack.lastOrNull() == Route.Circles) circles.refresh() }

    val invite by graph.invite.collectAsStateWithLifecycle()
    LaunchedEffect(invite) {
        when (val i = invite) {
            is Invite.Circle -> { stack.clear(); stack.add(Route.Circles); prefill = i.code }
            is Invite.Duo -> { stack.clear(); stack.add(Route.Circles); stack.add(Route.JoinDuo(i)) }
            null -> return@LaunchedEffect
        }
        graph.invite.value = null
    }

    when (val route = stack.last()) {
        Route.Circles -> {
            val state by circles.state.collectAsStateWithLifecycle()
            val partners by produceState(emptyMap<String, String>(), state.duos) {
                value = state.duos.mapNotNull { j ->
                    runCatching { graph.jars.members(j.id) }.getOrNull()?.firstOrNull { it.userId != me }?.let { j.id to it.displayName }
                }.toMap()
            }
            CirclesScreen(
                circles, partners, now, prefill,
                onOpenCircle = { stack.add(Route.CircleR(it)) },
                onOpenJar = { stack.add(Route.JarR(it)) },
                onStartDuo = { stack.add(Route.NewJar(null, emptyList(), emptyList())) },
                onTryDuoCode = { stack.add(Route.JoinDuo(Invite.Duo(app.jar.jar.cleanCode(it)))) },
                onProfile = { stack.add(Route.Profile) },
            )
        }
        Route.Profile -> ProfileScreen(remember { ProfileModel(graph.auth, scope, gate.cachedProfile()) }, onBack = ::pop)
        is Route.CircleR -> CircleScreen(
            route.circle, remember(route) { CircleModel(route.circle, graph.circles, graph.jars, scope) },
            onShare = graph.share,
            onNewJar = { jars, members -> stack.add(Route.NewJar(route.circle, jars, members.filter { it.userId != me })) },
            onOpenJar = { stack.add(Route.JarR(it)) },
            onLeave = { circles.leave(route.circle.id); pop() },
            onBack = ::pop,
        )
        is Route.NewJar -> NewJarScreen(
            remember(route) { NewJarModel(route.circle, route.mates, route.jars, graph.jars, scope) },
            route.circle?.name, myName, now, graph.share,
            onOpenJar = { stack.removeAt(stack.lastIndex); stack.add(Route.JarR(it)) },
            onClose = ::pop,
        )
        is Route.JoinDuo -> JoinDuoScreen(
            circles, route.invite, now,
            onJoined = { stack.removeAt(stack.lastIndex); stack.add(Route.JarR(it)) },
            onNotNow = ::pop,
        )
        is Route.JarR -> {
            val jar by produceState<Jar?>(null, route.id) { value = runCatching { graph.jars.jar(route.id) }.getOrNull() }
            val open = jar
            if (open == null) Backdrop({ CalmShapes() }) {
                Box(Modifier.fillMaxSize().systemBarsPadding().padding(JarDims.screenPad)) { BackChevron(::pop, stringResource(Res.string.back), app.jar.ui.theme.Jar.colors.ink) }
            } else {
                // The model's ticker lives in this screen's scope, so it stops when the screen leaves.
                val screenScope = rememberCoroutineScope()
                val model = remember(open.id) { JarModel(open, graph.jars, graph.notes, graph.drafts, Clock.System, screenScope, keep = scope) }
                // Leaving inside the undo window still deletes: the commit runs in the app scope.
                DisposableEffect(model) { onDispose(model::flush) }
                JarScreen(
                    model,
                    me.orEmpty(), myName, onBack = ::pop,
                    onDrop = {}, // Task 10: the note sheet
                    onEdit = {}, // Task 10: the note sheet, prefilled
                    onShare = graph.share,
                )
            }
        }
    }
}
