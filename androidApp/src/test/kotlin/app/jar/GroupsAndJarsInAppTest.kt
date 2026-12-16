package app.jar

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.jar.note.OpenedNote
import app.jar.jar.Opening
import app.jar.account.Profile
import app.jar.circle.Circle
import app.jar.circle.CircleHasNotes
import app.jar.circle.CircleRepository
import app.jar.circle.HomeCache
import app.jar.circle.JoinResult
import app.jar.circle.Member
import app.jar.circle.StubCircles
import app.jar.circle.StubJars
import app.jar.jar.HomeJar
import app.jar.jar.Jar
import app.jar.jar.JarRepository
import app.jar.jar.JarSummary
import app.jar.jar.Streak
import app.jar.note.DropResult
import app.jar.note.EditableNote
import app.jar.note.JarKind
import app.jar.note.NoteDelete
import app.jar.note.NoteDraft
import app.jar.note.NoteRepository
import app.jar.note.NoteSealed
import app.jar.note.Visibility
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A group and its jars in the whole app, on the smallest screen, against a server that can lose its signal at any moment. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class GroupsAndJarsInAppTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val at = Instant.fromEpochSeconds(1_900_000_000)
    private val me = Member("u1", "Asha", "")
    private val priya = Member("u2", "Priya", "")
    private val gang = Circle("c1", "Gang", "OLDCOD", 7, LocalTime(18, 0), "u1")
    private val duo = HomeJar("d1", null, null, JarKind.Letters, Visibility.Duo, code = "XY34ZW", createdBy = "u1", memberCount = 1, droppedCount = 0, myDropped = false, nextOpening = at, leaveDeletes = true)
    private val groupJar = HomeJar("g1", "c1", "Gang", JarKind.Worries, Visibility.Circle, createdBy = "u1", memberCount = 1, droppedCount = 1, myDropped = true, nextOpening = at)
    private val noSignal = "No signal. Try again when you're back online."

    private fun lost(): Nothing = throw IOException("no signal")

    private inner class Jars : JarRepository by StubJars() {
        var home = listOf<HomeJar>(); var people = listOf(me); var notes = 0; var down = false; var refuses = false
        var leaves = 0; var leave: suspend () -> Unit = {}
        /** Holds a jar's own reads until completed. */
        var gate: CompletableDeferred<Unit>? = null
        private fun <T> up(v: T) = if (down) lost() else v
        override suspend fun duos() = up(home.filter { it.visibility == Visibility.Duo }.map { it.toJar() })
        var mineDown = false
        override suspend fun mine() = if (mineDown) lost() else up(home)
        var past = emptyList<Opening>()
        override suspend fun openings() = up(past)
        override suspend fun jar(id: String): Jar = if (refuses) error("no rows") else up(home.first { it.id == id }.toJar())
        // Only the people of a two-person jar have rows of their own: a group's are its members.
        override suspend fun members(jarId: String): List<Member> { gate?.await(); return up(if (jarId == "d1") people else emptyList()) }
        override suspend fun summary(jarId: String) = if (refuses) error("not_member") else up(JarSummary(notes, notes, 0, false, at))
        override suspend fun streaks(jarId: String) = up(people.map { Streak(it.userId, it.displayName, "", false, if (it == me) notes else 0) })
        override suspend fun leave(jarId: String) { leaves++; leave.invoke() }
    }
    private inner class Groups : CircleRepository by StubCircles() {
        var list = listOf(gang); var people = listOf(me, priya); var down = false
        /** Runs before every change; throw to refuse it, wait to make it slow. */
        var change: suspend () -> Unit = {}
        private fun <T> up(v: T) = if (down) lost() else v
        override suspend fun mine() = up(list)
        override suspend fun counts() = up(mapOf("c1" to people.size))
        override suspend fun members(id: String) = up(people)
        // As remove_circle_member does: the code changes too.
        override suspend fun removeMember(id: String, userId: String) { change(); people = people.filter { it.userId != userId }; newCode(id) }
        override suspend fun leave(id: String) { change(); list = emptyList() }
        override suspend fun delete(id: String) { change(); list = emptyList() }
        override suspend fun rename(id: String, name: String) { change(); list = list.map { it.copy(name = name) } }
        override suspend fun newCode(id: String): String { change(); list = list.map { it.copy(code = "NEWCOD") }; return "NEWCOD" }
        override suspend fun create(name: String): Circle { change(); return Circle("c9", name, "AB12CD", 7, LocalTime(18, 0), "u1").also { list = list + it } }
        override suspend fun join(code: String) = if (code == gang.code) { list = list + gang; JoinResult.Joined } else JoinResult.NotFound
    }
    private class Drafts : KeptDeletes() {
        var list = listOf<NoteDraft>()
        val saved = mutableListOf<NoteDraft>()
        override suspend fun save(d: NoteDraft) { saved += d }
        override suspend fun all() = list
        override suspend fun remove(id: String) { list = list.filter { it.id != id } }
    }
    private val log = mutableListOf<String>()
    private inner class Notes : NoteRepository by NoNotes() {
        var mine = listOf<EditableNote>(); var delete: suspend () -> Unit = {}
        var opened: (Instant) -> List<OpenedNote> = { emptyList() }
        override suspend fun opened(jarId: String, openedAt: Instant) = opened(openedAt)
        override suspend fun editable(jarId: String) = mine.filter { it.jarId == jarId }
        override suspend fun delete(n: EditableNote) { delete.invoke(); log += "delete ${n.id}"; mine = mine.filter { it.id != n.id } }
    }

    private val jars = Jars(); private val groups = Groups(); private val drafts = Drafts()
    private val notes = Notes()
    private val auth = OfflineAuth()
    private val shared = mutableListOf<String>(); private val copied = mutableListOf<String>()
    private val store = Store()
    private val owner = object : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
    }

    /** The app as it was last left: the phone remembers what the server has. [jarId] opens from a reminder. */
    private fun launch(jarId: String? = null) {
        store.put("profile.cache", Json.encodeToString(Profile.serializer(), Profile("u1", "Asha")))
        HomeCache(store, "u1").apply { saveHome(groups.list, emptyList(), mapOf("c1" to groups.people.size)); saveHomeJars(jars.home) }
        val started = graph != null
        graph = AppGraph(
            auth = auth, store = store, googleIdToken = { null }, circles = groups, jars = jars, notes = notes, drafts = drafts,
            share = { shared += it }, copy = { copied += it }, openJar = MutableStateFlow(jarId), backHandler = { e, b -> BackHandler(e, b) },
        )
        shown = true
        if (!started) rule.setContent { if (shown) CompositionLocalProvider(LocalLifecycleOwner provides owner) { key(graph) { App(graph!!) } } }
        rule.waitForIdle()
    }
    private var graph by mutableStateOf<AppGraph?>(null)
    /** False once the activity is gone; a later [launch] is a new process that has only what the phone stored. */
    private var shown by mutableStateOf(true)
    private fun destroy() { shown = false; rule.waitForIdle() }
    private fun stop() { rule.runOnUiThread { owner.registry.currentState = Lifecycle.State.CREATED }; rule.waitForIdle() }
    private fun resume() {
        rule.runOnUiThread { owner.registry.currentState = Lifecycle.State.STARTED; owner.registry.currentState = Lifecycle.State.RESUMED }
        rule.waitForIdle()
    }
    private fun click(t: String) { rule.onAllNodesWithText(t).onLast().performClick(); rule.waitForIdle() }
    private fun scrollTo(t: String) { rule.onNodeWithText(t).performScrollTo(); click(t) }
    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    private fun no(vararg t: String) = t.forEach { rule.onNodeWithText(it, substring = true).assertDoesNotExist() }
    private fun yes(vararg t: String) = t.forEach { rule.onNodeWithText(it, substring = true).assertExists() }
    private fun groupList() { click("Profile"); scrollTo("Your groups") }
    private fun openGroup() { launch(); groupList(); click("Gang"); yes("Jars in this group") }
    private fun gate(then: () -> Unit = {}): Pair<CompletableDeferred<Unit>, suspend () -> Unit> { val g = CompletableDeferred<Unit>(); return g to { g.await(); then() } }
    private fun finish(g: CompletableDeferred<Unit>) { g.complete(Unit); rule.waitForIdle() }

    /** In view beside the button, and read out without interrupting. */
    private fun seen(t: String) = rule.onNodeWithText(t).assertIsDisplayed()
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

    @Test
    fun afterRemovingSomeoneTheInviteHasTheNewCodeAndTheGroupsTheNewCount() {
        openGroup(); click("Priya"); click("Remove them")
        no("Priya"); click("Invite")
        assertTrue("NEWCOD" in shared.single(), shared.single())
        back(); groupList(); yes("Only you")
    }

    @Test
    fun aRemovalThatFailsIsSeen() {
        openGroup(); groups.change = { lost() }
        click("Priya"); click("Remove them")
        yes("Priya"); seen(noSignal)
    }

    @Test
    fun aFriendWhoJoinedWhileIWasAwayIsThereOnReturn() {
        jars.home = listOf(duo); launch("d1"); yes("Your friend hasn't joined")
        jars.home = listOf(duo.copy(memberCount = 2, partnerName = "Priya")); jars.people = listOf(me, priya)
        resume(); no("Your friend hasn't joined"); yes("With Priya")
        rule.onNodeWithText("Priya").assertExists() // her own row
    }

    @Test
    fun someoneWhoJoinedTheGroupWhileIWasAwayIsThereOnReturn() {
        groups.people = listOf(me); openGroup(); no("Priya")
        groups.people = listOf(me, priya); resume(); yes("Priya")
    }

    @Test
    fun aFailedLeaveIsSeenBesideTheButton() {
        jars.home = listOf(duo.copy(memberCount = 2, partnerName = "Priya")); jars.people = listOf(me, priya); jars.leave = { lost() }
        launch("d1"); scrollTo("Leave"); click("Leave")
        seen(noSignal); yes("With Priya")
        resume(); seen(noSignal) // reading the jar again does not take it away
    }

    @Test
    fun aSlowLeaveShowsItIsHappeningAndIsSentOnce() {
        val (g, slow) = gate(); jars.leave = slow; jars.home = listOf(duo.copy(memberCount = 2)); jars.people = listOf(me, priya)
        launch("d1"); scrollTo("Leave"); click("Leave")
        rule.onNodeWithText("Leaving…").performScrollTo().assertIsNotEnabled().performClick()
        rule.onNodeWithText("Rename").assertIsNotEnabled()
        no("Leave this jar?")
        jars.home = emptyList(); resume(); yes("Leaving…") // the server is done before its answer is here
        finish(g)
        assertEquals(1, jars.leaves)
        yes("Make your first jar"); no("no longer")
    }

    @Test
    fun aJarOnlyIAmInIsBeingDeleted() {
        val (g, slow) = gate(); jars.leave = slow; jars.home = listOf(duo); launch("d1")
        scrollTo("Delete"); click("Delete jar"); yes("Deleting…"); finish(g)
    }

    @Test
    fun aLeaveThatFailsAfterGoingBackIsSaidOnHomeUntilTheNextScreen() {
        val (g, slow) = gate { lost() }; jars.leave = slow; jars.home = listOf(duo); launch("d1")
        scrollTo("Delete"); click("Delete jar"); back(); no(noSignal)
        finish(g); seen("Letters: $noSignal")
        click("Profile"); back()
        no(noSignal)
    }

    @Test
    fun aGroupLeftIsNotOnHomeEvenIfTheSignalDropsAfter() {
        jars.home = listOf(groupJar); groups.people = listOf(me); openGroup()
        scrollTo("Leave group"); jars.down = true; click("Leave")
        no("Jars in this group"); click("Home"); no("Worries"); yes("Make your first jar")
        assertEquals(emptyList(), HomeCache(store, "u1").homeJars())
    }

    @Test
    fun aJarLeftIsNotOnHomeEvenIfTheSignalDropsAfter() {
        jars.home = listOf(duo); jars.leave = { jars.down = true; groups.down = true }; launch("d1")
        scrollTo("Delete"); click("Delete jar")
        no("Letters"); yes("Make your first jar")
        assertEquals(null, HomeCache(store, "u1").jar("d1"))
    }

    @Test
    fun aGroupIAmNoLongerInClosesAndSaysSo() {
        openGroup(); groups.list = emptyList(); groups.people = emptyList(); resume()
        no("OLDCOD"); seen("You're no longer in Gang.")
    }

    @Test
    fun aJarIAmNoLongerInClosesAndSaysSo() {
        jars.home = listOf(duo); jars.refuses = true; launch("d1"); yes("Something went wrong")
        jars.home = emptyList(); resume()
        no("Something went wrong"); seen("You're no longer in Letters.")
    }

    @Test
    fun aJarThatIsGoneBeforeItOpensClosesToo() {
        jars.refuses = true; launch("d1")
        no("Couldn't open this jar."); seen("You're no longer in that jar.")
    }

    @Test
    fun noGroupClosesWhenOnlyThePhoneSaysSo() {
        openGroup(); jars.down = true; groups.down = true
        HomeCache(store, "u1").saveHome(emptyList(), emptyList(), emptyMap()); resume()
        yes("Jars in this group"); no("no longer")
    }

    @Test
    fun nothingClosesWhenOnlyThePhoneSaysSo() {
        jars.home = listOf(duo); launch("d1")
        jars.home = emptyList(); jars.down = true; groups.down = true
        HomeCache(store, "u1").saveHomeJars(emptyList()); resume()
        yes("Add a memory"); no("no longer")
    }

    @Test
    fun aNoteBeingWrittenIsNotTakenAwayWithTheJar() {
        jars.home = listOf(duo); launch("d1"); click("Add a memory")
        rule.onNodeWithContentDescription("Your memory").performTextInput("my words"); rule.waitForIdle()
        jars.home = emptyList(); resume(); yes("my words")
        rule.onNodeWithContentDescription("Close").performClick(); rule.waitForIdle()
        click("Close anyway"); yes("You're no longer in Letters.")
    }

    @Test
    fun aRefusedNoteCanBeCopiedAndDeleted() {
        jars.home = listOf(duo)
        drafts.list = listOf(NoteDraft("n1", "d1", JarKind.Letters, at, body = "my words", authorId = "u1", failed = DropResult.Invalid))
        launch("d1"); yes("The jar couldn't take this memory.", "my words")
        scrollTo("Copy text"); assertEquals(listOf("my words"), copied)
        rule.onNodeWithContentDescription("Delete memory").performScrollTo().performClick(); rule.waitForIdle()
        yes("this is the only copy"); assertEquals(1, drafts.list.size)
        click("Delete memory"); no("The jar couldn't take this memory."); assertEquals(emptyList(), drafts.list)
    }

    @Test
    fun aRefusedNoteWhoseJarIsGoneIsOnHome() {
        val note = NoteDraft("n1", "d1", JarKind.Letters, at, body = "my words", authorId = "u1", failed = DropResult.NotMember, jarName = "Goa")
        jars.home = listOf(duo); drafts.list = listOf(note, note.copy(id = "n2", jarId = "d2", jarName = null, body = "", photoFile = "p"), note.copy(id = "n3", authorId = "u2", body = "hers"), note.copy(id = "n4", body = "on its way", failed = null))
        launch(); yes("Your memory couldn't be added to Letters", "Photo"); no("Goa", "my words") // the jar is there, with the note in it
        jars.home = emptyList(); resume()
        yes("Your memory couldn't be added to Goa", "my words"); no("hers", "on its way")
        scrollTo("Copy text"); assertEquals(listOf("my words"), copied)
        rule.onAllNodesWithContentDescription("Delete memory").onFirst().performScrollTo().performClick(); rule.waitForIdle()
        yes("this is the only copy"); back(); assertEquals(4, drafts.list.size)
        rule.onAllNodesWithContentDescription("Delete memory").onFirst().performScrollTo().performClick(); rule.waitForIdle()
        click("Delete memory"); no("Goa", "my words"); assertEquals(listOf("n2", "n3", "n4"), drafts.list.map { it.id })
    }

    @Test
    fun afterTheOpeningOnlyNotesStillSealedAreCounted() {
        jars.home = listOf(groupJar.copy(openedAt = Clock.System.now() - 1.hours, openedCount = 3)); groups.people = listOf(me)
        launch("g1"); click("Go to the jar")
        yes("Gang · Nothing inside"); no("Nothing inside yet")
        jars.notes = 2; resume(); yes("Gang · 2 memories")
    }

    @Test
    fun aloneInAGroupLeavingItsJarSaysNobodyWillRead() {
        jars.home = listOf(groupJar); jars.notes = 2; groups.people = listOf(me); launch("g1")
        scrollTo("Leave"); no("for the others to read"); yes("nobody will be able to read what's inside")
    }

    @Test
    fun aloneInAGroupLeavingItSaysNobodyWillRead() {
        groups.people = listOf(me); openGroup(); scrollTo("Leave group"); yes("nobody will be able to read its memories")
    }

    // Every action of the group screen, through the app to the server and back.

    @Test
    fun renamingAGroupShowsTheNewNameAtOnce() {
        openGroup(); scrollTo("Rename")
        rule.onNode(hasSetTextAction()).performTextReplacement("Goa people"); click("Save")
        yes("Goa people"); no("Gang")
    }

    @Test
    fun aNewCodeShowsAtOnce() {
        openGroup(); scrollTo("New code"); click("Make new code")
        yes("NEWCOD"); no("OLDCOD")
    }

    @Test
    fun aRenameOrNewCodeThatFailsIsSeenOnlyUntilTheNextTry() {
        openGroup(); groups.change = { lost() }
        scrollTo("New code"); click("Make new code"); seen(noSignal)
        resume(); seen(noSignal)
        groups.change = {}; scrollTo("Rename"); click("Save"); no(noSignal)
        groups.change = { lost() }; scrollTo("Rename"); click("Save"); seen(noSignal)
    }

    @Test
    fun aNewCodeThatFailsAfterGoingBackIsSaidOnce() {
        val (g, slow) = gate { lost() }; openGroup(); groups.change = slow
        scrollTo("New code"); click("Make new code"); back(); finish(g)
        seen("Gang: $noSignal")
        click("Home"); no(noSignal)
    }

    @Test
    fun aJarsFailureSaidOnItsGroupsScreenNamesTheJar() {
        val (g, slow) = gate { lost() }; jars.leave = slow; jars.home = listOf(groupJar); openGroup()
        rule.onNodeWithText("Worries").performScrollTo(); click("Worries"); scrollTo("Leave"); click("Leave"); back(); finish(g)
        yes("Jars in this group"); seen("Worries: $noSignal")
    }

    @Test
    fun deletingAGroupEndsOnHomeWithoutItsJars() {
        val (g, slow) = gate(); jars.home = listOf(groupJar); openGroup(); groups.change = slow
        scrollTo("Delete"); click("Delete group")
        rule.onNodeWithText("Deleting…").assertIsNotEnabled(); rule.onNodeWithText("Leave group").assertIsNotEnabled()
        jars.down = true; finish(g)
        no("Jars in this group"); click("Home"); no("Worries"); yes("Make your first jar")
        groupList(); no("Gang")
    }

    @Test
    fun aGroupWithNotesIsNotDeletedAndSaysWhy() {
        openGroup(); groups.change = { throw CircleHasNotes() }
        scrollTo("Delete"); click("Delete group")
        seen("Its jars hold memories, so it can't be deleted."); yes("Jars in this group")
        rule.onNodeWithText("Leave group").assertIsEnabled()
    }

    @Test
    fun theGroupsButtonStartsAJarForIt() {
        openGroup()
        click("Start a jar for this group")
        rule.onNode(hasSetTextAction()).performTextInput("Goa"); rule.waitForIdle()
        yes("Start Goa", "Gang")
    }

    @Test
    fun theGroupsSheetCountsPeopleAndJars() {
        jars.home = listOf(groupJar, groupJar.copy(id = "g2"), duo); launch(); groupList()
        yes("2 people · 2 jars")
    }

    @Test
    fun tryAgainReadsTheGroupsPeopleAndItsJars() {
        launch(); HomeCache(store, "u1").forgetCircle("c1")
        groupList(); groups.down = true; jars.down = true
        click("Gang"); yes(noSignal)
        groups.down = false; jars.down = false; jars.home = listOf(groupJar)
        click("Try again"); yes("Priya", "Worries")
    }

    @Test
    fun theFriendIsNamedWhileTheirJarIsStillLoading() {
        rule.mainClock.autoAdvance = false // placeholders breathe without end
        jars.gate = CompletableDeferred(); jars.home = listOf(duo.copy(memberCount = 2, partnerName = "Priya", leaveDeletes = false))
        launch("d1"); rule.mainClock.advanceTimeBy(500)
        yes("With Priya")
        rule.onNodeWithContentDescription("Loading who has added memories")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun aFriendWhoLeftIsStillNamed() {
        jars.home = listOf(duo.copy(memberCount = 2, partnerName = "Priya")); launch("d1")
        yes("With Priya"); no("For two")
    }

    @Test
    fun aGroupCodeThatIsAFriendsOpensTheirInvite() {
        launch(); groupList(); scrollTo("Join with a code")
        rule.onNodeWithContentDescription("Group code").performScrollTo().performTextInput("xy34zw"); scrollTo("Join group")
        yes("No group with that code"); scrollTo("Try it as a code for two"); yes("Join the jar")
    }

    /** In Start a jar with no groups yet, [pick] done, then into Gang by its code. */
    private fun joinWhileStarting(pick: () -> Unit) {
        groups.list = emptyList(); jars.home = listOf(duo); launch(); click("New jar"); pick()
        scrollTo("Start a group"); scrollTo("Join with a code")
        rule.onNodeWithContentDescription("Group code").performScrollTo().performTextInput("OLDCOD"); scrollTo("Join group")
    }
    private fun picked(t: String, on: Boolean) = rule.onNode(hasText(t) and SemanticsMatcher.expectValue(SemanticsProperties.Selected, on)).assertExists()

    @Test
    fun aGroupJoinedWhileStartingAJarIsPicked() {
        joinWhileStarting {}; picked("Gang", true)
    }

    @Test
    fun aGroupJoinedWhileStartingAJarNeverReplacesAChoice() {
        joinWhileStarting { scrollTo("Just for me") }; picked("Gang", false); picked("Just for me", true)
    }

    @Test
    fun aGroupThatCouldNotStartKeepsItsName() {
        launch(); groupList(); scrollTo("Start a group"); groups.change = { lost() }
        rule.onNode(hasSetTextAction()).performTextInput("Goa people"); scrollTo("Start group")
        yes(noSignal, "Goa people")
        groups.change = {}; scrollTo("Start group"); no("Start group"); rule.onNodeWithText("Goa people").assertExists()
    }

    // Deleting a note, which nothing the person does next may lose.

    private fun mine(id: String, words: String, jar: String = "d1") = EditableNote(id, jar, Clock.System.now() - 1.hours, body = words)
    private fun inTheJar(vararg n: EditableNote, jar: String = "d1") {
        jars.home = listOf(duo.copy(memberCount = 2, partnerName = "Priya", leaveDeletes = false), groupJar); jars.people = listOf(me, priya)
        jars.leave = { log += "leave" }; notes.mine = n.toList(); launch(jar)
    }
    private fun deleteFirst() { rule.onAllNodesWithContentDescription("Delete memory").onFirst().performScrollTo().performClick(); rule.waitForIdle() }

    @Test
    fun leavingTheJarRightAfterADeleteSendsTheDeleteFirst() {
        inTheJar(mine("n1", "first words"), mine("n2", "other words")); deleteFirst(); deleteFirst()
        scrollTo("Leave"); click("Leave")
        assertEquals(listOf("delete n1", "delete n2", "leave"), log)
    }

    @Test
    fun aJarIsNotLeftWhileItsDeletesCannotBeSent() {
        inTheJar(mine("n1", "first words")); notes.delete = { lost() }; deleteFirst()
        scrollTo("Leave"); click("Leave"); seen(noSignal); assertEquals(emptyList(), log)
        notes.delete = {}; scrollTo("Leave"); click("Leave"); assertEquals(listOf("delete n1", "leave"), log)
    }

    @Test
    fun leavingTheAppRightAfterADeleteSendsIt() {
        inTheJar(mine("n1", "first words")); deleteFirst()
        assertEquals(listOf("n1"), drafts.waiting.keys.toList()); assertEquals(emptyList(), log) // on the phone already, not sent yet
        stop(); assertEquals(listOf("delete n1"), log); assertEquals(0, drafts.waiting.size)
    }

    @Test
    fun aDeleteOutlivesTheScreens() {
        val (g, slow) = gate(); inTheJar(mine("n1", "first words")); notes.delete = slow; deleteFirst()
        destroy(); finish(g); assertEquals(listOf("delete n1"), log)
    }

    @Test
    fun aDeleteMadeWithNoSignalIsHiddenAfterARestartAndSentOnTheNextReturn() {
        inTheJar(mine("n1", "first words")); notes.delete = { lost() }; deleteFirst(); stop(); destroy()
        rule.runOnUiThread { owner.registry.currentState = Lifecycle.State.RESUMED }
        launch("d1"); yes("Add a memory"); no("first words"); assertEquals(listOf("n1"), drafts.waiting.keys.toList())
        notes.delete = {}; resume(); assertEquals(listOf("delete n1"), log)
        no("first words"); assertEquals(0, drafts.waiting.size)
    }

    @Test
    fun aDeleteKilledBeforeItWasSentIsSentAtTheNextStart() {
        val n = mine("n1", "first words"); drafts.waiting["n1"] = NoteDelete(n, duo.toJar(), "u1"); drafts.waiting["hers"] = NoteDelete(n.copy(id = "hers"), duo.toJar(), "u2")
        inTheJar(n); assertEquals(listOf("delete n1"), log); assertEquals(listOf("hers"), drafts.waiting.keys.toList())
    }

    @Test
    fun anUndoneDeleteIsNeverSent() {
        inTheJar(mine("n1", "first words")); deleteFirst(); click("Undo"); yes("first words")
        stop(); resume(); back(); destroy(); launch("d1"); yes("first words")
        assertEquals(emptyList(), log); assertEquals(0, drafts.waiting.size)
    }

    @Test
    fun aGroupIsNotLeftWhileDeletesInItsJarsCannotBeSent() {
        inTheJar(mine("n1", "first words", "g1"), jar = "g1"); notes.delete = { lost() }; groups.change = { log += "leave" }
        deleteFirst(); back(); groupList(); click("Gang"); scrollTo("Leave group"); click("Leave")
        seen(noSignal); yes("Jars in this group"); assertEquals(emptyList(), log)
        notes.delete = {}; scrollTo("Leave group"); click("Leave"); assertEquals(listOf("delete n1", "leave"), log)
    }

    @Test
    fun aNoteThatCanNoLongerBeDeletedIsToldOnceOnHome() {
        val n = mine("n1", "first words"); jars.home = listOf(duo); notes.delete = { throw NoteSealed() }
        drafts.waiting["n1"] = NoteDelete(n, duo.toJar(), "u1"); drafts.waiting["n2"] = NoteDelete(n.copy(id = "n2"), duo.toJar().copy(name = "Goa"), "u1")
        launch(); seen("Your memory in Letters couldn't be deleted.")
        stop(); resume(); seen("Your memory in Goa couldn't be deleted."); no("memory in Letters")
        stop(); resume(); no("couldn't be deleted"); assertEquals(0, drafts.waiting.size)
    }

    @Test
    fun signingOutSendsWhatWaitsFirst() {
        jars.home = listOf(duo); notes.delete = { lost() }; drafts.waiting["n1"] = NoteDelete(mine("n1", "x"), duo.toJar(), "u1")
        auth.onSignOut = { log += "sign out" }
        launch(); notes.delete = {}
        click("Profile"); scrollTo("Sign out")
        assertEquals(listOf("delete n1", "sign out"), log)
    }

    @Test
    fun whatHomeSaidIsGoneOnTheNextReturnButNotWhatHappenedMeanwhile() {
        val (g, slow) = gate { lost() }; jars.leave = slow; jars.home = listOf(duo); launch("d1")
        scrollTo("Delete"); click("Delete jar"); back(); stop(); finish(g)
        resume(); seen("Letters: $noSignal")
        stop(); resume(); no(noSignal)
    }

    @Test
    fun aGroupIAmLeavingIsNotSaidToBeLost() {
        val (g, slow) = gate(); openGroup(); groups.change = slow
        scrollTo("Leave group"); click("Leave")
        groups.list = emptyList(); resume() // the server is done before its answer is here
        yes("Jars in this group"); finish(g); no("Jars in this group", "no longer")
    }

    /** Home's question starts one in the jar only I read, and it can be sent to another. */
    @Test
    fun aMemoryFromHomeGoesToMyOwnJarUnlessMoved() {
        jars.home = listOf(duo.copy(name = "Us"), duo.copy(id = "p1", visibility = Visibility.Private, name = "Diary")); launch()
        click("What made you smile today?"); yes("Only you will read it.")
        rule.onNodeWithContentDescription("Your memory").performTextInput("my words"); rule.waitForIdle()
        click("Diary"); click("Us"); yes("Signed with your name.", "my words")
        click("Keep it")
        assertEquals(listOf("d1" to "my words"), drafts.saved.map { it.jarId to it.body })
    }

    // What has opened, which stays readable for good.

    private val ny2024 = Instant.parse("2024-12-31T14:30:00Z")
    private val ny2025 = Instant.parse("2025-12-31T14:30:00Z")

    @Test
    fun everyOpeningIsKeptByYearAndReadAgain() {
        jars.home = listOf(duo.copy(name = "Us"), groupJar.copy(name = "Goa"))
        jars.past = listOf(Opening("d1", ny2024, 2), Opening("d1", ny2025, 5), Opening("g1", ny2025, 1), Opening("gone", ny2024, 4))
        notes.opened = { at -> listOf(OpenedNote("n1", "u2", at, "words of ${if (at == ny2024) "2024" else "2025"}", null, null, null, null, "Priya")) }
        launch(); click("Opened")
        yes("2025", "2024", "2 jars · 6 memories", "1 jar · 2 memories")
        rule.onAllNodesWithText("Us").onLast().performScrollTo(); click("Us")
        yes("Us, 2024"); click("Open your memories"); yes("words of 2024")
        back(); back(); yes("Years you've opened")
    }

    @Test
    fun whatOpenedSaysWhyItCannotBeReadAndTriesAgain() {
        jars.home = listOf(duo.copy(name = "Us")); jars.past = listOf(Opening("d1", ny2024, 2)); launch()
        jars.down = true; click("Opened"); yes("Couldn't load what you've opened. $noSignal")
        jars.down = false; click("Try again"); yes("2024", "Us"); no(noSignal)
        click("Home"); yes("Your jars"); no(noSignal)
    }

    @Test
    fun beforeAnythingOpensItSaysWhenWithoutCounting() {
        launch(); click("Opened"); yes("Nothing has opened yet. Your jars open on 31 December, 8 pm")
    }

    @Test
    fun theOpeningNotificationLeadsToWhatOpened() {
        jars.home = listOf(duo.copy(name = "Us")); jars.past = listOf(Opening("d1", ny2024, 2)); launch("d1"); yes("Add a memory")
        graph!!.showOpened.value = true; rule.waitForIdle()
        yes("Years you've opened", "2024"); back(); yes("Your jars")
    }

    /** 8 pm on the day, in the middle of a sentence. */
    @Test
    fun aTappedNotificationWaitsForTheMemoryBeingWritten() {
        jars.home = listOf(duo.copy(name = "Us")); jars.past = listOf(Opening("d1", ny2024, 2)); launch("d1")
        click("Add a memory"); rule.onNodeWithContentDescription("Your memory").performTextInput("half a sent")
        graph!!.showOpened.value = true; rule.waitForIdle()
        yes("half a sent"); no("Years you've opened")
        back(); click("Close anyway"); yes("Years you've opened")
    }

    @Test
    fun theJarsNotBeingThereIsNotNothingOpened() {
        jars.past = listOf(Opening("d1", ny2024, 2)); jars.mineDown = true; launch(); click("Opened")
        no("Nothing has opened yet"); yes("Couldn't load what you've opened. $noSignal")
        jars.home = listOf(duo.copy(name = "Us")); jars.mineDown = false; click("Try again"); yes("2024", "Us")
    }

    @Test
    fun anInviteToldOnTheWelcomeScreenIsAskedForAfterSigningIn() {
        auth.signedInUserId.value = null; auth.profile = Profile("u1", "Asha"); launch()
        click("I have an invite"); yes("Sign in first, then add your code.")
        auth.signedInUserId.value = "u1"; rule.waitForIdle()
        rule.onNodeWithContentDescription("Group code").assertExists()
    }
}
