package app.jar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.jar.nav.Route
import app.jar.remind.MutedCircles
import app.jar.nav.rememberBackStack
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import app.jar.circle.Circle
import app.jar.circle.CircleModel
import app.jar.circle.CircleScreen
import app.jar.circle.CircleRepository
import app.jar.circle.HomeCache
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import app.jar.ui.components.GlassButton
import app.jar.circle.CirclesModel
import app.jar.home.CirclesSheet
import app.jar.home.HomeModel
import app.jar.home.HomeScreen
import app.jar.home.rememberNow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
import app.jar.note.DropNoteModel
import app.jar.note.DropNoteSheet
import app.jar.note.EditNoteModel
import app.jar.note.NoteEditor
import app.jar.note.NoteMedia
import app.jar.note.NoteRepository
import app.jar.note.release
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CalmShapes
import app.jar.ui.theme.JarDims
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.back
import jar.shared.generated.resources.jar_open_failed
import jar.shared.generated.resources.retry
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
    /** The phone's unsent notes, on disk so they survive the app being killed. */
    val drafts: DraftStore,
    /** Asks the platform to upload waiting drafts when there is a network. */
    val enqueueUpload: () -> Unit = {},
    /** Stops any queued or running upload (the account was deleted). */
    val cancelUpload: () -> Unit = {},
    /** The platform's photo, voice and place pickers for one note's draft folder. */
    val media: (mediaId: String) -> NoteMedia = { NoteMedia.None },
    /** Whether the phone is online right now; editing a sent note needs it. */
    val online: @Composable () -> Boolean = { true },
    val share: (String) -> Unit,
    /** Puts text on the clipboard. */
    val copy: (String) -> Unit = {},
    val invite: MutableStateFlow<Invite?> = MutableStateFlow(null),
    /** A jar id from a tapped reminder, cleared once handled. */
    val openJar: MutableStateFlow<String?> = MutableStateFlow(null),
    /** A circle was muted or unmuted (null), or its day/time changed (its id): the platform reschedules. */
    val onRemindersChanged: (circleId: String?) -> Unit = {},
    /** After the first successful drop: the platform may ask to post notifications. */
    val afterDrop: () -> Unit = {},
    /** The platform back gesture; a no-op where there is none. */
    val backHandler: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> },
)

private class NoteSheet(val editor: NoteEditor, val editing: Boolean)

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
    // "Have an invite code?" opens the circles sheet on its join field (nothing joins until Join). An invite link opens a join card instead.
    var prefill by rememberSaveable { mutableStateOf<String?>(null) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val me = graph.auth.signedInUserId.value
    val cache = remember { HomeCache(graph.store, me.orEmpty()) }
    val circles = remember { CirclesModel(graph.circles, graph.jars, scope, cache) }
    val home = remember { HomeModel(graph.jars, cache, scope) }
    var homeNote by remember { mutableStateOf<NoteSheet?>(null) }
    var homeDropped by remember { mutableIntStateOf(0) }
    val myName = remember { gate.cachedProfile()?.displayName.orEmpty() }
    val now = rememberNow()
    var focusJar by remember { mutableStateOf<String?>(null) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    graph.backHandler(stack.size > 1) { pop() }
    fun refreshHome() { home.refresh(); circles.refresh() }
    LaunchedEffect(stack.size) { if (stack.lastOrNull() == Route.Home) refreshHome() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshHome() }
    graph.backHandler(sheetOpen && stack.last() == Route.Home) { sheetOpen = false }
    fun closeNote(sent: Boolean) {
        // Once saving or saved, the seal is playing: Back and the close button wait for it.
        homeNote?.editor?.state?.value?.let { if (!sent && (it.saved || it.saving)) return }
        homeNote?.let { s -> scope.launch { s.editor.release(graph.drafts) } }
        homeNote = null
        home.refresh()
        if (sent) { homeDropped++; graph.afterDrop() }
    }
    // The upload runs in the background: look again for a while so Home notices the note once it lands.
    LaunchedEffect(homeDropped) { if (homeDropped > 0) repeat(8) { delay(3.seconds); home.refresh() } }
    graph.backHandler(homeNote != null) { closeNote(false) }

    val invite by graph.invite.collectAsStateWithLifecycle()
    LaunchedEffect(invite) {
        when (val i = invite) {
            null -> return@LaunchedEffect
            else -> {
                // No stale sheet or back handler may outlive the card: close the circles sheet and any open drop sheet first.
                sheetOpen = false; prefill = null
                homeNote?.let { s -> if (s.editor.state.value.let { !it.saved && !it.saving }) scope.launch { s.editor.release(graph.drafts) } }
                homeNote = null
                stack.clear(); stack.add(Route.Home)
                stack.add(if (i is Invite.Circle) Route.JoinCircle(i) else Route.JoinDuo(i as Invite.Duo))
            }
        }
        graph.invite.value = null
    }

    val reminderJar by graph.openJar.collectAsStateWithLifecycle()
    LaunchedEffect(reminderJar) {
        val id = reminderJar ?: return@LaunchedEffect
        stack.clear(); stack.add(Route.Home); stack.add(Route.JarR(id))
        graph.openJar.value = null
    }

    when (val route = stack.last()) {
        Route.Home -> {
            val cs by circles.state.collectAsStateWithLifecycle()
            val homeState by home.state.collectAsStateWithLifecycle()
            val online = graph.online()
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().semantics { if (sheetOpen || homeNote != null) hideFromAccessibility() }) {
                    HomeScreen(
                        home, now, myName, cs.circles,
                        onCircles = { prefill = null; sheetOpen = true },
                        onProfile = { stack.add(Route.Profile) },
                        onOpenJar = { stack.add(Route.JarR(it)) },
                        onDrop = { j -> homeNote = NoteSheet(DropNoteModel(j.toJar(), graph.drafts, graph.enqueueUpload, Clock.System, me.orEmpty()), false) },
                        onShare = graph.share,
                        onNewJar = { stack.add(Route.NewJar(null, emptyList(), emptyList())) },
                        onHaveCode = { prefill = ""; sheetOpen = true },
                        focusJar = focusJar, onFocused = { focusJar = null },
                    )
                }
                if (sheetOpen) CirclesSheet(
                    circles, me.orEmpty(), homeState.jars.mapNotNull { j -> j.circleId }.groupingBy { it }.eachCount(), prefill,
                    onShare = graph.share,
                    onPeople = { sheetOpen = false; stack.add(Route.CircleR(it)) },
                    onTryDuoCode = { sheetOpen = false; stack.add(Route.JoinDuo(Invite.Duo(app.jar.jar.cleanCode(it)))) },
                    onClose = { sheetOpen = false; refreshHome() },
                    myName = myName, now = now,
                )
                homeNote?.let { sh ->
                    // Swallow touches so nothing reaches Home underneath.
                    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                        DropNoteSheet(sh.editor, remember(sh) { graph.media(sh.editor.mediaId) }, Clock.System.now(), offline = !online, onClose = ::closeNote)
                    }
                }
            }
        }
        Route.Profile -> {
            val muted = remember { MutedCircles(graph.store) }
            var mutedIds by remember { mutableStateOf(muted.ids()) }
            val mine by produceState(emptyList<Circle>()) { value = runCatching { graph.circles.mine() }.getOrDefault(emptyList()) }
            ProfileScreen(
                remember { ProfileModel(graph.auth, scope, gate.cachedProfile(), graph.drafts, graph.cancelUpload) }, onBack = ::pop,
                circles = mine, muted = mutedIds,
                onMute = { id, m -> muted.set(id, m); mutedIds = muted.ids(); graph.onRemindersChanged(null) },
            )
        }
        is Route.CircleR -> CircleScreen(
            route.circle, remember(route) { CircleModel(route.circle, graph.circles, graph.jars, scope, cache) { graph.onRemindersChanged(it) } },
            onShare = graph.share,
            onCopy = graph.copy,
            onNewJar = { jars, members -> stack.add(Route.NewJar(route.circle, jars, members.filter { it.userId != me })) },
            onOpenJar = { stack.add(Route.JarR(it)) },
            onLeave = { circles.leave(route.circle.id); pop() },
            onBack = ::pop,
            me = me.orEmpty(), myName = myName, now = now,
        )
        is Route.NewJar -> {
            // From Home there is no circle yet: the picker chooses one (or a duo) and the model is rebuilt as if opened from it.
            val cs by circles.state.collectAsStateWithLifecycle()
            var picked by remember(route) { mutableStateOf<Circle?>(null) }
            val loaded by produceState<Pair<List<Jar>, List<Member>>?>(null, picked) {
                value = null
                value = picked?.let { c ->
                    runCatching { graph.jars.jars(c.id) to graph.circles.members(c.id) }.getOrNull() ?: cache.circle(c.id)
                }
            }
            val circle = route.circle ?: picked?.takeIf { loaded != null }
            val (jars, mates) = if (route.circle != null) route.jars to route.mates else (loaded?.first.orEmpty() to loaded?.second.orEmpty().filter { it.userId != me })
            NewJarScreen(
                remember(route, circle, loaded) { NewJarModel(circle, mates, jars, graph.jars, scope) },
                circle?.name, now,
                onOpenJar = { stack.removeAt(stack.lastIndex); stack.add(Route.JarR(it)) },
                onClose = ::pop,
                circles = if (route.circle == null) cs.circles else emptyList(),
                onPickCircle = { picked = it },
            )
        }
        is Route.JoinCircle -> app.jar.circle.JoinCircleScreen(
            circles, route.invite, now,
            onJoined = { stack.clear(); stack.add(Route.Home) },
            onNotNow = { stack.clear(); stack.add(Route.Home) },
        )
        is Route.JoinDuo -> JoinDuoScreen(
            circles, route.invite, now,
            onJoined = { focusJar = it; stack.removeAt(stack.lastIndex) },
            onNotNow = ::pop,
        )
        is Route.JarR -> {
            var tries by remember(route) { mutableIntStateOf(0) }
            // From the cache first, so a jar opens with no signal; the network only for one never seen on this phone.
            val jar by produceState<Result<Jar>?>(null, route.id, tries) {
                value = cache.jar(route.id)?.let { Result.success(it) } ?: runCatching { graph.jars.jar(route.id) }
            }
            val open = jar?.getOrNull()
            if (open == null) Backdrop({ CalmShapes() }) {
                Column(Modifier.fillMaxSize().systemBarsPadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                    BackChevron(::pop, stringResource(Res.string.back), app.jar.ui.theme.Jar.colors.ink)
                    if (jar?.isFailure == true) {
                        Text(stringResource(Res.string.jar_open_failed), style = app.jar.ui.theme.Jar.type.body)
                        GlassButton(stringResource(Res.string.retry), { tries++ })
                    }
                }
            } else OpenJar(graph, open, me.orEmpty(), myName, scope, circles.state.collectAsStateWithLifecycle().value.circles.firstOrNull { it.id == open.circleId }, ::pop)
        }
    }
}

@Composable
private fun OpenJar(graph: AppGraph, open: Jar, me: String, myName: String, scope: CoroutineScope, circle: Circle?, pop: () -> Unit) {
    // The model's ticker lives in this screen's scope, so it stops when the screen leaves.
    val screenScope = rememberCoroutineScope()
    val model = remember(open.id) { JarModel(open, graph.jars, graph.notes, graph.drafts, me, Clock.System, screenScope, keep = scope) }
    // Leaving inside the undo window still deletes: the commit runs in the app scope.
    DisposableEffect(model) { onDispose(model::flush) }
    // The sheet sits over the jar, which stays composed beneath it so the drop can play when a note lands.
    var sheet by remember(open.id) { mutableStateOf<NoteSheet?>(null) }
    var dropped by remember(open.id) { mutableIntStateOf(0) }
    val online = graph.online()
    fun close(sent: Boolean) {
        // Once saving or saved, the seal is playing: Back and the close button wait for it.
        sheet?.editor?.state?.value?.let { if (!sent && (it.saved || it.saving)) return }
        sheet?.let { scope.launch { it.editor.release(graph.drafts) } }
        sheet = null
        model.refresh()
        if (sent) { dropped++; graph.afterDrop() }
    }
    // The upload runs in the background: look again for a while so the note drops in once it lands.
    LaunchedEffect(dropped) { if (dropped > 0) repeat(8) { delay(3.seconds); model.refresh() } }
    graph.backHandler(sheet != null) { close(false) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().semantics { if (sheet != null) hideFromAccessibility() }) {
            JarScreen(
                model,
                me, myName, onBack = pop,
                onDrop = { sheet = NoteSheet(DropNoteModel(open, graph.drafts, graph.enqueueUpload, Clock.System, me), false) },
                onEdit = { n -> sheet = NoteSheet(EditNoteModel(open, n, graph.drafts, graph.notes), true) },
                onShare = graph.share,
                onEditDraft = { d -> sheet = NoteSheet(DropNoteModel(open, graph.drafts, graph.enqueueUpload, Clock.System, me, initial = d), false) },
                onLeft = pop, circle = circle,
            )
        }
        sheet?.let { s ->
            // Swallow touches so nothing reaches the jar underneath.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                DropNoteSheet(s.editor, remember(s) { graph.media(s.editor.mediaId) }, Clock.System.now(), offline = !online, editing = s.editing, onClose = ::close)
            }
        }
    }
}
