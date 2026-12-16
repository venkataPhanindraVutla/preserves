package app.jar

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.jar.account.AuthRepository
import app.jar.account.Destination
import app.jar.account.FirstRunScreen
import app.jar.account.KeyValueStore
import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.account.ProfileModel
import app.jar.account.ProfileScreen
import app.jar.account.SessionGate
import app.jar.account.SignInModel
import app.jar.account.SignInScreen
import app.jar.circle.Circle
import app.jar.circle.CircleContent
import app.jar.circle.CircleModel
import app.jar.circle.CircleRepository
import app.jar.circle.CirclesModel
import app.jar.circle.HomeCache
import app.jar.home.CirclesSheet
import app.jar.home.HomeModel
import app.jar.home.HomeScreen
import app.jar.home.refreshAtOpenings
import app.jar.home.rememberNow
import app.jar.jar.DeleteRefused
import app.jar.jar.Invite
import app.jar.jar.Jar
import app.jar.jar.JarModel
import app.jar.jar.JarOpening
import app.jar.jar.JarRepository
import app.jar.jar.JarScreen
import app.jar.jar.JoinDuoScreen
import app.jar.jar.NewJarForm
import app.jar.jar.NewJarModel
import app.jar.jar.NewJarScreen
import app.jar.jar.OpenedScreen
import app.jar.jar.Opening
import app.jar.jar.PastContent
import app.jar.jar.PastModel
import app.jar.jar.With
import app.jar.jar.cleanCode
import app.jar.jar.isOpened
import app.jar.jar.memoriesInside
import app.jar.nav.Route
import app.jar.nav.rememberBackStack
import app.jar.jar.PastState
import app.jar.note.DraftStore
import app.jar.note.DropNoteModel
import app.jar.note.DropNoteSheet
import app.jar.note.EditNoteModel
import app.jar.note.EditableNote
import app.jar.note.Goes
import app.jar.note.NoVoicePlayer
import app.jar.note.OpenDraft
import app.jar.note.NoteDelete
import app.jar.note.NoteDeletes
import app.jar.note.NoteDraft
import app.jar.note.NoteEditor
import app.jar.note.NoteMedia
import app.jar.note.NoteRepository
import app.jar.note.Visibility
import app.jar.note.VoicePlayer
import app.jar.note.mine
import app.jar.note.release
import app.jar.remind.MutedCircles
import app.jar.ui.components.Tab
import app.jar.ui.theme.JarTheme
import app.jar.ui.title
import app.jar.ui.who
import app.jar.ui.whoLine
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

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
    /** The opening-day notification was tapped: show what opened. */
    val showOpened: MutableStateFlow<Boolean> = MutableStateFlow(false),
    /** A circle was muted or unmuted (null), or its day/time changed (its id): the platform reschedules. */
    val onRemindersChanged: (circleId: String?) -> Unit = {},
    /** After the first successful drop: the platform may ask to post notifications. */
    val afterDrop: () -> Unit = {},
    /** Deletes on their way to the server; the platform passes the one its upload worker uses too. */
    val deletes: NoteDeletes = NoteDeletes(drafts, notes, { auth.signedInUserId.value }, enqueueUpload),
    /** Finishes what the person confirmed (delete, leave, rename) even when the screens are gone; the platform passes one that lives as long as the app. */
    val work: CoroutineScope = MainScope(),
    /** Plays the voice notes of an opened jar; the default plays nothing. */
    val voice: VoicePlayer = NoVoicePlayer,
    /** The platform back gesture; a no-op where there is none. */
    val backHandler: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> },
)

private class NoteSheet(val jar: Jar, val editor: NoteEditor, val editing: Boolean)

/** A [NoteSheet] as it is kept when Android closes the app behind a photo picker: [from] or [note] is what was being changed. */
@Serializable
private class UnkeptNote(val jar: Jar, val draft: NoteDraft, val from: NoteDraft? = null, val note: EditableNote? = null)

/** Session-driven navigation: the gate picks sign-in, first run or home; home is the circles list. */
@Composable
fun App(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val gate = remember { SessionGate(graph.auth, graph.store, scope) }
    val destination by gate.destination.collectAsStateWithLifecycle()
    // Said on the welcome screen; Home then asks for the code once they are in.
    var hasCode by rememberSaveable { mutableStateOf(false) }
    JarTheme {
        when (destination) {
            Destination.LOADING -> Unit
            Destination.SIGN_IN -> SignInScreen(remember { SignInModel(graph.auth, scope, graph.store) { Clock.System.now().toEpochMilliseconds() } }, graph.googleIdToken, { hasCode = it }, graph.backHandler)
            Destination.FIRST_RUN -> FirstRunScreen(remember { ProfileModel(graph.auth, scope, onSaved = gate::keep) }, onSaved = gate::refresh)
            Destination.HOME -> Home(graph, gate, scope, hasCode) { hasCode = false }
        }
    }
}

@Composable
private fun Home(graph: AppGraph, gate: SessionGate, scope: CoroutineScope, hasCode: Boolean, onCodeAsked: () -> Unit) {
    val stack = rememberBackStack()
    // "Have an invite code?" opens the circles sheet on its join field (nothing joins until Join). An invite link opens a join card instead.
    var prefill by rememberSaveable { mutableStateOf<String?>(null) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(hasCode) { if (hasCode) { prefill = ""; sheetOpen = true; onCodeAsked() } }
    val me = graph.auth.signedInUserId.value
    val cache = remember { HomeCache(graph.store, me.orEmpty()) { graph.auth.signedInUserId.value == me } }
    val home = remember { HomeModel(graph.jars, cache, scope) }
    // Outside a group its notes can't be deleted any more, so what the person deleted there goes first.
    val circles = remember { CirclesModel(graph.circles, graph.jars, graph.work, cache, onJoined = home::awaitJars, beforeLeaving = { id -> graph.deletes.send { it.jar.circleId == id } }) }
    // The memory being written, from Home or on a jar's page. It lives above both, so nothing but the person closes it.
    val writing = rememberSaveable(stateSaver = Saver<NoteSheet?, String>(
        save = { s -> s?.takeIf { !it.editor.state.value.saved }?.let { Json.encodeToString(UnkeptNote.serializer(), UnkeptNote(it.jar, it.editor.state.value.draft, (it.editor as? DropNoteModel)?.initial, (it.editor as? EditNoteModel)?.note)) } },
        restore = { json -> runCatching { Json.decodeFromString(UnkeptNote.serializer(), json) }.getOrNull()?.let { u ->
            if (u.note != null) NoteSheet(u.jar, EditNoteModel(u.jar, u.note, graph.drafts, graph.notes, written = u.draft), true)
            else NoteSheet(u.jar, DropNoteModel(u.jar, graph.drafts, graph.enqueueUpload, Clock.System, me.orEmpty(), u.from, u.draft), false)
        } },
    )) { mutableStateOf(null) }
    var homeNote by writing
    DisposableEffect(homeNote) {
        val waiting = (homeNote?.editor as? DropNoteModel)?.initial ?: return@DisposableEffect onDispose { }
        OpenDraft.id = waiting.id
        onDispose { OpenDraft.id = null; graph.enqueueUpload() }
    }
    // A tapped notification or invite waits for it.
    val free = homeNote == null
    var homeDropped by remember { mutableIntStateOf(0) }
    val myProfile by gate.profile.collectAsStateWithLifecycle()
    val myName = myProfile?.displayName.orEmpty()
    val homeJars by home.state.collectAsStateWithLifecycle()
    val now = rememberNow(seen = homeJars.jars)
    var focusJar by remember { mutableStateOf<String?>(null) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** The bottom bar: Home is always under the other two, so Back leads there. */
    fun show(tab: Tab) {
        stack.clear(); stack.add(Route.Home)
        when (tab) { Tab.Home -> Unit; Tab.Opened -> stack.add(Route.Past); Tab.Profile -> stack.add(Route.Profile) }
    }
    val past = remember { PastModel(graph.jars, scope) }
    // What became of something done in a group, or in a jar the person has left since: said by a group's screen, Profile or Home, whichever they are on first.
    var said by remember { mutableStateOf<Notice?>(null) }
    fun say(n: Notice) { said = n }
    /** [said], for the screen that shows it: leaving that screen is having read it. */
    @Composable
    fun saidHere(): Notice? {
        val now = said
        var read by remember { mutableStateOf<Notice?>(null) }
        SideEffect { read = now }
        DisposableEffect(Unit) { onDispose { if (said === read) said = null } }
        return now
    }

    // A try at starting a jar that got no answer: its id, its name, and the request that settles whether it was made.
    var unsure by remember { mutableStateOf<Triple<String, String, Int>?>(null) }
    fun newJarModel(start: Circle?, form: NewJarForm = NewJarForm(with = start?.let { With.Group(it.id) })) =
        NewJarModel(start, circles.state.value.circles, me.orEmpty(), graph.jars, graph.circles, cache, scope, form,
            onStarted = { unsure = null; home.add(it) }, onFailed = { id, name -> unsure = Triple(id, name, home.refresh()) })
    // The jar being started lives above its screen: looking at a group on the way, or the app being killed, keeps what was filled in.
    var newJar by rememberSaveable(stateSaver = Saver<NewJarModel?, String>(
        save = { m -> m?.takeIf { stack.any { it is Route.NewJar } }?.let { Json.encodeToString(NewJarForm.serializer(), it.state.value.form) } },
        restore = { json -> runCatching { Json.decodeFromString(NewJarForm.serializer(), json) }.getOrNull()?.let { f -> newJarModel(stack.firstNotNullOfOrNull { (it as? Route.NewJar)?.circle }, f) } },
    )) { mutableStateOf(null) }
    LaunchedEffect(unsure, homeJars.fresh) {
        val (id, name, n) = unsure ?: return@LaunchedEffect
        if (homeJars.fresh < n) return@LaunchedEffect
        unsure = null
        // The form says it itself while it is there.
        val filling = stack.any { it is Route.NewJar } && newJar?.state?.value?.form?.ids?.containsValue(id) == true
        if (!filling && homeJars.jars.none { it.id == id }) say(Notice(Msg.JAR_NOT_STARTED, name))
    }
    fun startJar(group: Circle?) {
        val filling = stack.indexOfLast { it is Route.NewJar }
        // Back to the form they left to look at the group, now for that group.
        if (filling >= 0 && group != null) { newJar?.pick(With.Group(group.id)); while (stack.lastIndex > filling) pop() }
        else { newJar = newJarModel(group); stack.add(Route.NewJar(group)) }
    }
    graph.backHandler(stack.size > 1) { pop() }
    fun refreshHome() { home.refresh(); circles.refresh() }
    // Goes up when the app comes back to the front and when the jars open: the jar or group on screen then reads itself again too.
    var returns by remember { mutableIntStateOf(0) }
    fun cameBack() {
        refreshHome(); returns++
        graph.work.launch {
            if (graph.deletes.waiting().isEmpty()) return@launch
            graph.deletes.send()
            refreshHome(); returns++
        }
    }
    LaunchedEffect(stack.size) { if (stack.lastOrNull() == Route.Home) refreshHome() }
    // What Home or Profile said before the app was left has been read; what happened meanwhile has not.
    var read by remember { mutableStateOf<Notice?>(null) }
    // Coming back, the session is still being read: asking before that would go out signed out.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (said === read) said = null
        read = null
        scope.launch { graph.auth.awaitLoaded(); cameBack() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (stack.last() == Route.Home || stack.last() == Route.Profile) read = said }
    // Someone sitting in the app when the opening passes sees it open without doing anything.
    // Started again on every resume, so it only runs in the foreground and never trusts a wait made before a sleep.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            refreshAtOpenings(Clock.System, kotlin.random.Random.nextLong(0, 5_000).milliseconds, { at -> home.state.value.jars.any { it.openedAt == at && it.openedCount > 0 } }) { cameBack() }
        }
    }
    graph.backHandler(sheetOpen && stack.last().let { it == Route.Home || it == Route.Profile || it is Route.NewJar }) { sheetOpen = false }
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
    graph.backHandler(homeNote != null && stack.last() == Route.Home) { closeNote(false) }

    val invite by graph.invite.collectAsStateWithLifecycle()
    LaunchedEffect(invite, free) {
        if (!free) return@LaunchedEffect
        when (val i = invite) {
            null -> return@LaunchedEffect
            else -> {
                // No stale sheet or back handler may outlive the card.
                sheetOpen = false; prefill = null
                stack.clear(); stack.add(Route.Home)
                stack.add(if (i is Invite.Circle) Route.JoinCircle(i) else Route.JoinDuo(i as Invite.Duo))
            }
        }
        graph.invite.value = null
    }

    val reminderJar by graph.openJar.collectAsStateWithLifecycle()
    LaunchedEffect(reminderJar, free) {
        val id = reminderJar?.takeIf { free } ?: return@LaunchedEffect
        stack.clear(); stack.add(Route.Home); stack.add(Route.JarR(id))
        graph.openJar.value = null
    }

    val showOpened by graph.showOpened.collectAsStateWithLifecycle()
    LaunchedEffect(showOpened, free) { if (showOpened && free) { show(Tab.Opened); graph.showOpened.value = false } }

    // Notes of mine the server would not take; a jar shows its own. Read again with every look at the list, and on coming back.
    var refused by remember { mutableStateOf(emptyList<NoteDraft>()) }
    suspend fun readRefused() { refused = graph.drafts.mine(me.orEmpty()).filter { it.failed != null } }
    LaunchedEffect(homeJars, returns, stack.last()) { readRefused() }
    var dropping by remember { mutableStateOf<NoteDraft?>(null) }
    graph.backHandler(dropping != null && stack.last() == Route.Home) { dropping = null }

    // A note of mine that can't be deleted any more, said once, on Home.
    val refusals by graph.deletes.refusals.collectAsStateWithLifecycle()
    var undeleted by remember { mutableStateOf<NoteDelete?>(null) }
    val undeletedIn = undeleted?.jar?.title()
    LaunchedEffect(refusals, returns) { undeleted = graph.deletes.refused().firstOrNull() }
    LaunchedEffect(undeleted, said, stack.last()) {
        val d = undeleted ?: return@LaunchedEffect
        if (said != null || stack.last() != Route.Home) return@LaunchedEffect
        withContext(NonCancellable) {
            graph.deletes.forget(d.note.id)
            say(Notice(Msg.NOTE_NOT_DELETED, undeletedIn))
            undeleted = graph.deletes.refused().firstOrNull()
        }
    }

    /** A new memory from Home, for a jar only I read when there is one: it can be moved before it is kept. */
    fun add() {
        val jars = homeJars.jars
        val to = jars.firstOrNull { it.visibility == Visibility.Private } ?: jars.firstOrNull() ?: return
        homeNote = NoteSheet(to.toJar(), DropNoteModel(to.toJar(), graph.drafts, graph.enqueueUpload, Clock.System, me.orEmpty()), false)
    }

    /** The memory being written from Home, over it. */
    @Composable
    fun HomeNote() {
        val online = graph.online()
        homeNote?.let { sh ->
            val at = sh.editor.state.collectAsStateWithLifecycle().value.draft.jarId
            // A jar that is gone from the list meanwhile keeps the name it had.
            var jar by remember(sh) { mutableStateOf<app.jar.jar.HomeJar?>(null) }
            homeJars.jars.firstOrNull { it.id == at }?.let { if (it != jar) jar = it }
            // Swallow touches so nothing reaches the screen underneath.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                DropNoteSheet(
                    sh.editor, remember(sh) { graph.media(sh.editor.mediaId) }, Goes(at, jar?.title().orEmpty(), jar?.who(), jar?.memoriesInside(now) ?: 0), offline = !online, editing = sh.editing, onClose = ::closeNote,
                    jars = homeJars.jars, now = now, onMove = { (sh.editor as? DropNoteModel)?.moveTo(it.toJar()) }, backHandler = graph.backHandler,
                )
            }
        }
    }

    @Composable
    fun GroupsSheet() {
        val homeState by home.state.collectAsStateWithLifecycle()
        CirclesSheet(
            circles, homeState.jars.mapNotNull { j -> j.circleId }.groupingBy { it }.eachCount(), prefill,
            onOpen = { sheetOpen = false; stack.add(Route.CircleR(it)) },
            onTryDuoCode = { sheetOpen = false; stack.add(Route.JoinDuo(Invite.Duo(app.jar.jar.cleanCode(it)))) },
            onClose = { sheetOpen = false; refreshHome() },
        )
    }

    when (val route = stack.last()) {
        Route.Home -> {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().semantics { if (sheetOpen || homeNote != null || dropping != null) hideFromAccessibility() }) {
                    HomeScreen(
                        home, now, myName, myProfile?.avatar.orEmpty(),
                        onTab = ::show,
                        onOpenJar = { stack.add(Route.JarR(it)) },
                        onAdd = ::add,
                        onNewJar = { startJar(null) },
                        onHaveCode = { prefill = ""; sheetOpen = true },
                        focusJar = focusJar, onFocused = { focusJar = null }, said = saidHere(),
                        // Once the jars are known: before that, its jar may still come.
                        refused = if (homeJars.loading && homeJars.jars.isEmpty()) emptyList() else refused.filter { d -> homeJars.jars.none { it.id == d.jarId } },
                        onCopy = graph.copy, onDeleteRefused = { dropping = it },
                    )
                }
                if (sheetOpen) GroupsSheet()
                HomeNote()
                dropping?.let { d -> DeleteRefused({ dropping = null; scope.launch { graph.drafts.remove(d.id); readRefused() } }, { dropping = null }) }
            }
        }
        Route.Profile -> {
            val muted = remember { MutedCircles(graph.store) }
            var mutedIds by remember { mutableStateOf(muted.ids()) }
            val mine = circles.state.collectAsStateWithLifecycle().value.circles
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().semantics { if (sheetOpen) hideFromAccessibility() }) {
                    ProfileScreen(
                        remember { ProfileModel(graph.auth, graph.work, gate.cachedProfile(), graph.drafts, graph.cancelUpload, gate::keep,
                            beforeSignOut = { withTimeoutOrNull(5.seconds) { graph.deletes.send() } }) },
                        onTab = ::show, onGroups = { prefill = null; sheetOpen = true }, onHaveCode = { prefill = ""; sheetOpen = true },
                        circles = mine, muted = mutedIds,
                        onMute = { id, m -> muted.set(id, m); mutedIds = muted.ids(); graph.onRemindersChanged(null) },
                        backHandler = graph.backHandler, said = saidHere(),
                    )
                }
                if (sheetOpen) GroupsSheet()
            }
        }
        Route.Past -> {
            LaunchedEffect(returns) { past.refresh() }
            val read = past.state.collectAsStateWithLifecycle().value
            // Without the jars there are no names to show them by: still loading, or not read, but never "nothing".
            val unnamed = homeJars.jars.isEmpty() && !read.openings.isNullOrEmpty() && (homeJars.fresh == 0 || homeJars.loading || homeJars.error != null || homeJars.offline)
            PastContent(if (unnamed) PastState(error = homeJars.error ?: Notice(Msg.NO_SIGNAL).takeIf { homeJars.offline }) else read, homeJars.jars, { stack.add(Route.OpenedR(it)) }, ::show) { past.refresh(); home.refresh() }
        }
        is Route.OpenedR -> {
            val jar = homeJars.jars.firstOrNull { it.id == route.opening.jarId }
            // Left or deleted meanwhile: there is nothing to read here any more.
            if (jar == null) { if (!homeJars.loading) LaunchedEffect(Unit) { pop() } }
            else OpenedScreen(jar, route.opening, me.orEmpty(), now, graph.notes, graph.voice, onBack = ::pop, backHandler = graph.backHandler, hidden = { graph.deletes.waiting().map { it.note.id }.toSet() })
        }
        is Route.CircleR -> {
            val cs by circles.state.collectAsStateWithLifecycle()
            val homeState by home.state.collectAsStateWithLifecycle()
            // The list's copy has a new name or code as soon as it is saved.
            val circle = cs.circles.firstOrNull { it.id == route.circle.id } ?: route.circle
            fun sayOf(n: Notice) = say(n.copy(about = (circles.state.value.circles.firstOrNull { it.id == route.circle.id } ?: route.circle).name))
            val model = remember(route) {
                CircleModel(route.circle, graph.circles, graph.work, cache, onFailed = ::sayOf, onRemoved = ::refreshHome) { graph.onRemindersChanged(it) }
            }
            val state by model.state.collectAsStateWithLifecycle()
            OnReturn(returns) { model.refresh() }
            // Its jars come from Home's list, read again here for what others added.
            var asked by remember(route) { mutableIntStateOf(Int.MAX_VALUE) }
            LaunchedEffect(route) { home.refresh(); asked = circles.refresh() }
            // A slow leave or delete can end after the person has moved on: the group goes from under them, and its jars from Home.
            fun gone() { stack.remove(route); home.forget { it.circleId == circle.id } }
            // Deleted by its maker, or I was taken out: only the server's own list says so.
            val lost = cs.fresh >= asked && !cs.offline && cs.circles.none { it.id == circle.id } &&
                cs.leaving != circle.id && cs.deleting != circle.id // my own doing, which ends by itself
            LaunchedEffect(lost) { if (lost) { cache.forgetCircle(circle.id); gone(); say(Notice(Msg.NOT_IN_GROUP, circle.name)) } }
            CircleContent(
                circle, state, homeState, me.orEmpty(), myName, now,
                saidHere()?.let { if (it.about == circle.name) it.copy(about = null) else it }, // its own name is on the screen already
                leaving = cs.leaving == circle.id, deleting = cs.deleting == circle.id,
                onBack = ::pop, onShare = graph.share, onCopy = graph.copy,
                onOpenJar = { stack.add(Route.JarR(it)) },
                onNewJar = { startJar(circle) },
                onReminder = { day, time -> said = null; model.setReminder(day, time) },
                onRemove = { said = null; model.remove(it.userId) },
                onRename = { said = null; circles.rename(circle.id, it, ::sayOf) },
                onNewCode = { said = null; circles.newCode(circle.id, ::sayOf) },
                onDelete = { said = null; circles.delete(circle.id, ::sayOf, ::gone) },
                onLeave = { said = null; circles.leave(circle.id, ::sayOf, ::gone) },
                onRetry = { model.refresh(); home.refresh() },
                backHandler = graph.backHandler,
            )
        }
        is Route.NewJar -> {
            val cs by circles.state.collectAsStateWithLifecycle()
            val model = newJar ?: remember(route) { newJarModel(route.circle) }
            LaunchedEffect(model, cs.circles, cs.loaded) { if (cs.loaded) model.setGroups(cs.circles, cs.started) }
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().semantics { if (sheetOpen) hideFromAccessibility() }) {
                    NewJarScreen(
                        model, now,
                        onOpenJar = { stack.removeAt(stack.lastIndex); stack.add(Route.JarR(it)) },
                        // Over this screen, so what was typed is still here with the new group in the list.
                        onStartGroup = { prefill = null; sheetOpen = true },
                        onClose = ::pop,
                    )
                }
                if (sheetOpen) GroupsSheet()
            }
        }
        is Route.JoinCircle -> app.jar.circle.JoinCircleScreen(
            circles, route.invite, now,
            onJoined = { stack.clear(); stack.add(Route.Home) },
            onNotNow = { stack.clear(); stack.add(Route.Home) },
        )
        is Route.JoinDuo -> JoinDuoScreen(
            circles, route.invite, now,
            onJoined = { focusJar = it; stack.clear(); stack.add(Route.Home) },
            onNotNow = ::pop,
        )
        is Route.JarR -> {
            // An opened jar (from Home's list, which is refreshed on resume) opens to its reader first; "Go to the jar" shows the normal screen.
            val homeState by home.state.collectAsStateWithLifecycle()
            val listed = homeState.jars.firstOrNull { it.id == route.id }
            val opened = listed?.takeIf { it.isOpened(now) }
            var asked by remember(route) { mutableIntStateOf(Int.MAX_VALUE) }
            LaunchedEffect(route) { asked = home.refresh() }
            // Deleted, or I am out of it: only the server's own list says so.
            val lost = listed == null && homeState.fresh >= asked && !homeState.offline
            fun gone() { stack.remove(route); cache.forgetJar(route.id); home.forget { it.id == route.id }; circles.refresh() }
            var inJar by rememberSaveable(route.id) { mutableStateOf(false) }
            // A sheet being written, or a delete that can still be undone, is never swapped out from under the person.
            var busy by remember(route.id) { mutableStateOf(!free) }
            // Back from the jar returns to the opened screen; the system Back handler for it is the one for this route.
            graph.backHandler(opened != null && inJar) { inJar = false; busy = false }
            if (opened != null && !inJar && !busy) OpenedScreen(opened, Opening(opened.id, checkNotNull(opened.openedAt), opened.openedCount), me.orEmpty(), now, graph.notes, graph.voice, onBack = ::pop, onGoToJar = { inJar = true }, backHandler = graph.backHandler, hidden = { graph.deletes.waiting().map { it.note.id }.toSet() })
            else {
                var tries by remember(route) { mutableIntStateOf(0) }
                // What this phone knows shows at once, with no signal too; the network only for a jar never seen on it.
                val known = remember(route) { cache.jar(route.id) }
                val jar by produceState(known?.let { Result.success(it) }, route.id, tries) {
                    value = known?.let { Result.success(it) }
                    if (known == null) value = runCatching { graph.jars.jar(route.id) }
                }
                val open = jar?.getOrNull()
                val jarName = open?.title()
                var leaving by remember(route) { mutableStateOf(false) }
                LaunchedEffect(lost, busy, leaving) { if (lost && !busy && !leaving) { gone(); say(Notice(Msg.NOT_IN_JAR, jarName)) } }
                if (open == null) JarOpening(jar?.isFailure == true, { tries++ }, ::pop)
                else OpenJar(graph, open, writing, me.orEmpty(), myName, scope, circles.state.collectAsStateWithLifecycle().value.circles.firstOrNull { it.id == open.circleId },
                    onLeft = ::gone,
                    onFailed = { n -> say(n.copy(about = home.state.value.jars.firstOrNull { it.id == route.id }?.name ?: jarName)) }, returns = returns, openedBefore = listed?.openedAt != null,
                    back = if (opened != null && inJar) ({ inJar = false; busy = false }) else ::pop, onBusy = { b, l -> busy = b; leaving = l }, onRenamed = { home.refresh() }, partner = listed?.partnerName,
                    // In its week the opened screen is the way in, and is already behind this one.
                    onReadPast = listed?.openedAt?.takeIf { opened == null }?.let { at -> { stack.add(Route.OpenedR(Opening(route.id, at, listed.openedCount))) } })
            }
        }
    }
}

/** Runs [block] each time [returns] goes up while this is on screen; not at first, when everything is being read anyway. */
@Composable
private fun OnReturn(returns: Int, block: () -> Unit) {
    val first = remember { returns }
    LaunchedEffect(returns) { if (returns != first) block() }
}

/** [onFailed] hears only what goes wrong once this has left the screen. [onBusy]: something is open here that must not be taken away, and whether I am leaving. */
@Composable
private fun OpenJar(
    graph: AppGraph, open: Jar, writing: MutableState<NoteSheet?>, me: String, myName: String, scope: CoroutineScope, circle: Circle?, onLeft: () -> Unit, onFailed: (Notice) -> Unit, returns: Int, openedBefore: Boolean,
    back: () -> Unit, onBusy: (Boolean, Boolean) -> Unit, onRenamed: () -> Unit, partner: String?, onReadPast: (() -> Unit)?,
) {
    // The model's ticker lives in this screen's scope, so it stops when the screen leaves.
    val screenScope = rememberCoroutineScope()
    var here by remember(open.id) { mutableStateOf(true) }
    val model = remember(open.id) { JarModel(open, graph.jars, graph.notes, graph.drafts, me, Clock.System, screenScope, keep = graph.work, onRenamed = onRenamed, deletes = graph.deletes) { if (!here) onFailed(it) } }
    // Leaving the screen or the app inside the undo window still deletes.
    DisposableEffect(model) { onDispose { here = false; model.flush() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.flush() }
    OnReturn(returns) { model.refresh() }
    // The sheet sits over the jar, which stays composed beneath it so the drop can play when a note lands.
    var sheet by writing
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
    val state by model.state.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    val busy = sheet != null || state.deleted != null || menuOpen
    LaunchedEffect(busy, state.leaving) { onBusy(busy, state.leaving) }
    DisposableEffect(Unit) { onDispose { onBusy(false, false) } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().semantics { if (sheet != null) hideFromAccessibility() }) {
            JarScreen(
                model,
                me, myName, onBack = back,
                onDrop = { sheet = NoteSheet(open, DropNoteModel(open, graph.drafts, graph.enqueueUpload, Clock.System, me), false) },
                onEdit = { n -> sheet = NoteSheet(open, EditNoteModel(open, n, graph.drafts, graph.notes), true) },
                onShare = graph.share,
                onEditDraft = { d -> sheet = NoteSheet(open, DropNoteModel(open, graph.drafts, graph.enqueueUpload, Clock.System, me, initial = d), false) },
                onLeft = onLeft, circle = circle, backHandler = graph.backHandler, onSheet = { menuOpen = it }, partner = partner, openedBefore = openedBefore, onCopy = graph.copy, onReadPast = onReadPast,
            )
        }
        sheet?.let { s ->
            // Swallow touches so nothing reaches the jar underneath.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                val jar = state.jar
                val friend = state.readers.firstOrNull { it.userId != me }?.displayName ?: partner
                val inside = state.summary?.let { if (jar.visibility == Visibility.Private) it.myNotes else it.totalNotes } ?: 0
                DropNoteSheet(
                    s.editor, remember(s) { graph.media(s.editor.mediaId) }, Goes(jar.id, jar.title(), whoLine(jar.visibility, circle?.name, friend), inside),
                    offline = !online, editing = s.editing, onClose = ::close, backHandler = graph.backHandler,
                )
            }
        }
    }
}
