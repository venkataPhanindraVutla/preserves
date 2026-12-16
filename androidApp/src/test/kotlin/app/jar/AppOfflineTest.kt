package app.jar

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import app.jar.account.AuthRepository
import app.jar.account.KeyValueStore
import app.jar.account.Profile
import app.jar.account.SessionGate
import app.jar.circle.Circle
import app.jar.circle.CircleRepository
import app.jar.circle.HomeCache
import app.jar.circle.JoinResult
import app.jar.circle.Member
import app.jar.jar.Jar
import app.jar.jar.JarJoinResult
import app.jar.jar.JarRepository
import app.jar.jar.JarSummary
import app.jar.jar.Streak
import app.jar.note.DraftStore
import app.jar.note.DropResult
import app.jar.note.EditableNote
import app.jar.note.JarKind
import app.jar.note.NoteDelete
import app.jar.note.NoteDraft
import app.jar.note.NoteRepository
import app.jar.note.Visibility
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import kotlin.test.assertEquals

private fun offline(): Nothing = throw IOException("no signal")

internal class Store : KeyValueStore {
    val map = mutableMapOf<String, String>()
    override fun get(key: String) = map[key]
    override fun put(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

/** Signed in as u1 with a stored session, and no signal. */
internal class OfflineAuth : AuthRepository {
    override val signedInUserId = MutableStateFlow<String?>("u1")
    override suspend fun awaitLoaded() {}
    override suspend fun sendEmailCode(email: String) = offline()
    override suspend fun verifyEmailCode(email: String, code: String) = offline()
    override suspend fun signInWithGoogleIdToken(idToken: String, rawNonce: String) = offline()
    var onSignOut: () -> Unit = { offline() }
    override suspend fun signOut() { onSignOut(); signedInUserId.value = null }
    /** What the server has for this person; null is no signal. */
    var profile: Profile? = null
    override suspend fun myProfile(): Profile = profile ?: offline()
    var takesName = false
    override suspend fun updateProfile(p: Profile) { if (!takesName) offline() }
    override suspend fun deleteAccount() = offline()
}

private class NoCircles : CircleRepository {
    var mine: List<Circle>? = null
    /** Set to accept a leave, held until completed. */
    var gate: CompletableDeferred<Unit>? = null
    override suspend fun mine(): List<Circle> = mine ?: offline()
    override suspend fun create(name: String): Circle = offline()
    override suspend fun join(code: String): JoinResult = offline()
    override suspend fun leave(id: String) { (gate ?: offline()).await(); mine = mine?.filter { it.id != id } }
    override suspend fun members(id: String): List<Member> = offline()
    override suspend fun counts(): Map<String, Int> = offline()
    override suspend fun setReminder(id: String, weekday: Int, time: LocalTime) = offline()
    override suspend fun rename(id: String, name: String) = offline()
    override suspend fun removeMember(id: String, userId: String) = offline()
    override suspend fun newCode(id: String): String = offline()
    override suspend fun delete(id: String) = offline()
}

private class NoJars : JarRepository {
    var asked = 0
    override suspend fun jar(id: String): Jar { asked++; offline() }
    override suspend fun duos(): List<Jar> = offline()
    override suspend fun create(circleId: String?, kind: JarKind, visibility: Visibility, name: String, id: String): Jar = offline()
    /** Set to let a jar for two be started. */
    var canStart = false
    override suspend fun createDuo(kind: JarKind, friendId: String?, name: String, id: String): Jar = if (canStart) Jar("new", null, kind, Visibility.Duo, "QR56ST", name = name, createdBy = "u1") else offline()
    override suspend fun join(code: String): JarJoinResult = offline()
    override suspend fun members(jarId: String): List<Member> = if (up) emptyList() else offline()
    /** True once the jar's own reads (people, counts) should succeed. */
    var up = false
    override suspend fun summary(jarId: String): JarSummary = if (up) JarSummary(0, 0, 0, false, kotlin.time.Instant.fromEpochSeconds(1_800_000_000)) else offline()
    override suspend fun streaks(jarId: String): List<Streak> = if (up) emptyList() else offline()
    var homeJars: List<app.jar.jar.HomeJar>? = null
    override suspend fun mine(): List<app.jar.jar.HomeJar> = homeJars ?: offline()
    /** Set to accept a rename or leave, held until completed. */
    var gate: CompletableDeferred<Unit>? = null
    val left = mutableListOf<String>()
    val renamed = mutableListOf<String?>()
    var past: List<app.jar.jar.Opening>? = null
    override suspend fun openings(): List<app.jar.jar.Opening> = past ?: offline()
    override suspend fun leave(jarId: String) { (gate ?: offline()).await(); left += jarId; homeJars = homeJars?.filter { it.id != jarId } }
    override suspend fun rename(jarId: String, name: String?) {
        (gate ?: offline()).await(); renamed += name
        homeJars = homeJars?.map { if (it.id == jarId) it.copy(name = name) else it }
    }
}

internal class NoNotes : NoteRepository {
    var editable: List<EditableNote>? = null
    val deleted = mutableListOf<String>()
    override suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray) = offline()
    override suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?): DropResult = offline()
    override suspend fun editable(jarId: String): List<EditableNote> = editable ?: offline()
    override suspend fun update(n: EditableNote): Boolean = offline()
    override suspend fun delete(n: EditableNote) { if (editable == null) offline(); deleted += n.id }
    override suspend fun removeMedia(bucket: String, path: String) = offline()
    override suspend fun opened(jarId: String, openedAt: kotlin.time.Instant): List<app.jar.note.OpenedNote> = offline()
    override suspend fun media(bucket: String, path: String): ByteArray = offline()
    override fun userId() = "u1"
}

/** A phone with no drafts, that keeps the deletes it is given. */
internal open class KeptDeletes : DraftStore by NoDrafts {
    val waiting = linkedMapOf<String, NoteDelete>()
    override suspend fun saveDelete(d: NoteDelete) { waiting[d.note.id] = d }
    override suspend fun deletes() = waiting.values.toList()
    override suspend fun removeDelete(id: String) { waiting.remove(id) }
}

internal object NoDrafts : DraftStore {
    override suspend fun save(d: NoteDraft) {}
    override suspend fun all() = emptyList<NoteDraft>()
    override suspend fun remove(id: String) {}
    override suspend fun readFile(name: String) = ByteArray(0)
    override suspend fun saveDelete(d: NoteDelete) {}
    override suspend fun deletes() = emptyList<NoteDelete>()
    override suspend fun removeDelete(id: String) {}
    override suspend fun clear() {}
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppOfflineTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val duo = Jar("d1", null, JarKind.Letters, Visibility.Duo, "XY34ZW")
    private val circle = Circle("c1", "Home", "AB12CD", 7, LocalTime(18, 0))
    private val jars = NoJars()
    private val circles = NoCircles()
    private val notes = NoNotes()

    private fun homeJar(openedAt: kotlin.time.Instant?, visibility: Visibility = Visibility.Duo) = app.jar.jar.HomeJar("d1", null, null, JarKind.Letters, visibility, code = "XY34ZW", createdBy = "u1", memberCount = 1, droppedCount = 0, myDropped = false, nextOpening = kotlin.time.Instant.fromEpochSeconds(1_800_000_000), openedAt = openedAt, openedCount = if (openedAt == null) 0 else 3)

    /** A launch with no signal that a reminder tap opens on [jarId]. */
    private fun launch(jarId: String?, cached: Boolean, openedAt: kotlin.time.Instant? = null, visibility: Visibility = Visibility.Duo, owner: androidx.lifecycle.LifecycleOwner = rule.activity, groups: List<Circle> = listOf(circle)) {
        val store = Store()
        store.put("profile.cache", Json.encodeToString(Profile.serializer(), Profile("u1", "Asha")))
        if (cached) HomeCache(store, "u1").apply {
            saveHome(groups, listOf(duo))
            saveHomeJars(listOf(homeJar(openedAt, visibility)))
        }
        val graph = AppGraph(
            auth = OfflineAuth(), store = store, googleIdToken = { null },
            circles = circles, jars = jars, notes = notes, drafts = KeptDeletes(), share = {},
            openJar = MutableStateFlow(jarId),
            backHandler = { enabled, onBack -> androidx.activity.compose.BackHandler(enabled, onBack) },
        )
        rule.setContent { androidx.compose.runtime.CompositionLocalProvider(androidx.lifecycle.compose.LocalLifecycleOwner provides owner) { App(graph) } }
        rule.waitForIdle()
    }

    @Test
    fun homeShowsLastSeenJarsOffline() {
        launch(null, cached = true)
        rule.onNodeWithText("Invite your friend").assertExists()
        rule.onNodeWithText("No signal. Showing what you last saw.").assertExists()
        rule.onNodeWithText("Something went wrong. Try again.").assertDoesNotExist()
    }

    @Test
    fun homeWithNothingCachedOffersToTryAgain() {
        launch(null, cached = false)
        rule.onNodeWithText("No signal. Try again when you're back online.").assertExists()
        jars.homeJars = listOf(homeJar(null))
        rule.onNodeWithText("Try again").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Invite your friend").assertExists()
    }

    @Test
    fun aNameTypedSurvivesStartingAGroupAndBackClosesOnlyTheSheet() {
        launch(null, cached = true, groups = emptyList())
        click("New jar")
        rule.onNode(hasSetTextAction()).performTextInput("Goa 2026"); click("Just for me")
        rule.onNodeWithText("Start a group").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Join with a code").assertExists()
        systemBack()
        rule.onNodeWithText("Join with a code").assertDoesNotExist()
        rule.onNodeWithText("Start Goa 2026").assertExists()
    }

    @Test
    fun jarOpensOfflineFromCache() {
        launch("d1", cached = true)
        rule.onNodeWithText("Add a memory").assertExists()
    }

    @Test
    fun jarWithNothingCachedShowsRetry() {
        launch("zz", cached = false)
        rule.onNodeWithText("Couldn't open this jar.").assertExists()
        val before = jars.asked
        rule.onNodeWithText("Try again").performClick()
        rule.waitForIdle()
        assertEquals(before + 1, jars.asked)
    }

    @Test
    fun aJarJustStartedShowsAtOnceAndSaysNobodyHasJoined() {
        jars.canStart = true
        launch(null, cached = true)
        click("New jar")
        rule.onNode(hasSetTextAction()).performTextInput("Goa 2026")
        rule.onNodeWithText("For two").performScrollTo(); click("For two")
        click("Start Goa 2026")
        rule.onNodeWithText("Goa 2026").assertExists()
        rule.onNodeWithText("Your friend hasn't joined. Code QR56ST").assertExists()
        assertEquals(0, jars.asked, "what was just made is known already")
    }

    private fun openGroup() { click("Profile"); rule.onNodeWithText("Your groups").performScrollTo(); click("Your groups"); rule.onAllNodesWithText("Home").onLast().performClick(); rule.waitForIdle(); rule.onNodeWithText("Jars in this group").assertExists() }

    @Test
    fun aGroupOpensFromTheListWithItsNameCodeAndWhatWentWrong() {
        launch(null, cached = true)
        openGroup()
        rule.onNodeWithText("Home").assertExists()
        rule.onNodeWithText("AB12CD").assertExists()
        rule.onNodeWithText("No signal. Try again when you're back online.").assertExists()
        systemBack()
        rule.onNodeWithText("Your groups").assertExists()
    }

    @Test
    fun leavingAGroupGoesBackOnlyOnceItIsDone() {
        val gate = CompletableDeferred<Unit>(); circles.gate = gate
        circles.mine = listOf(circle)
        launch(null, cached = true)
        openGroup()
        rule.onNodeWithText("Leave group").performScrollTo(); click("Leave group")
        click("Leave")
        rule.onNodeWithText("Jars in this group").assertExists()
        gate.complete(Unit); rule.waitForIdle()
        rule.onNodeWithText("Jars in this group").assertDoesNotExist()
        rule.onNodeWithText("Your groups").assertExists()
    }

    @Test
    fun aGroupLeaveThatFailsStaysAndSaysSo() {
        circles.mine = listOf(circle)
        launch(null, cached = true)
        openGroup()
        rule.onNodeWithText("Leave group").performScrollTo(); click("Leave group")
        click("Leave")
        rule.onNodeWithText("Jars in this group").assertExists()
        // Once in place of the people, who could not be read either, and once beside the button.
        assertEquals(2, rule.onAllNodesWithText("No signal. Try again when you're back online.").fetchSemanticsNodes().size)
    }

    private val recently get() = kotlin.time.Clock.System.now() - kotlin.time.Duration.parse("1h")

    private fun systemBack() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }

    @Test
    fun anOpenedJarOpensToItsOpenedScreen() {
        launch("d1", cached = true, openedAt = recently)
        rule.onNodeWithText("Go to the jar").assertExists()
        rule.onNodeWithText("Open your memories").assertExists()
        rule.onNodeWithText("Add a memory").assertDoesNotExist()
    }

    @Test
    fun goToTheJarShowsTheNormalScreenAndBackReturns() {
        launch("d1", cached = true, openedAt = recently)
        rule.onNodeWithText("Go to the jar").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Add a memory").assertExists()
        rule.onNodeWithText("Open your memories").assertDoesNotExist()
        rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Open your memories").assertExists()
        rule.onNodeWithText("Go to the jar").performClick(); rule.waitForIdle()
        systemBack()
        rule.onNodeWithText("Open your memories").assertExists()
    }

    @Test
    fun anOpenedPrivateJarAlsoOpensToItsOpenedScreen() {
        launch("d1", cached = true, openedAt = recently, visibility = Visibility.Private)
        rule.onNodeWithText("3 memories in Letters").assertExists()
        rule.onNodeWithText("Open your memories").assertExists()
    }

    @Test
    fun aJarOpenedMoreThanAWeekAgoShowsTheNormalScreen() {
        launch("d1", cached = true, openedAt = kotlin.time.Clock.System.now() - kotlin.time.Duration.parse("8d"))
        rule.onNodeWithText("Add a memory").assertExists()
        rule.onNodeWithText("Open your memories").assertDoesNotExist()
    }

    private val owner = object : androidx.lifecycle.LifecycleOwner {
        val registry = androidx.lifecycle.LifecycleRegistry.createUnsafe(this).apply { currentState = androidx.lifecycle.Lifecycle.State.RESUMED }
        override val lifecycle: androidx.lifecycle.Lifecycle get() = registry
    }

    /** The opening passes and Home's list is read again, as on a resume. */
    private fun theJarOpens() {
        jars.homeJars = listOf(homeJar(recently))
        rule.runOnUiThread { owner.registry.currentState = androidx.lifecycle.Lifecycle.State.STARTED; owner.registry.currentState = androidx.lifecycle.Lifecycle.State.RESUMED }
        rule.waitForIdle()
    }

    private fun click(text: String) { rule.onNodeWithText(text).performClick(); rule.waitForIdle() }

    /** Taps the screen's Leave button, then the sheet's, which comes last. */
    private fun confirmLeave() {
        rule.onNodeWithText("Leave").performScrollTo(); click("Leave")
        rule.onAllNodesWithText("Leave").onLast().performClick(); rule.waitForIdle()
    }

    private fun rename(to: String) {
        rule.onNodeWithText("Rename").performScrollTo(); click("Rename")
        rule.onNode(hasSetTextAction()).performTextInput(to)
        click("Save")
    }

    @Test
    fun aJarThatOpensWhileTheDropSheetIsUpKeepsTheWordsThenShowsOpened() {
        launch("d1", cached = true, owner = owner)
        rule.onNodeWithText("Add a memory").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Your memory").performTextInput("my typed words"); rule.waitForIdle()
        theJarOpens()
        rule.onNodeWithText("my typed words").assertExists()
        rule.onNodeWithText("Open your memories").assertDoesNotExist()
        rule.onNodeWithContentDescription("Close").performClick(); rule.waitForIdle()
        click("Close anyway")
        rule.onNodeWithText("Open your memories").assertExists()
    }

    @Test
    fun aJarThatOpensWhileADeleteCanBeUndoneWaitsForIt() {
        jars.up = true; notes.editable = listOf(EditableNote("n1", "d1", kotlin.time.Clock.System.now() - kotlin.time.Duration.parse("1h")))
        launch("d1", cached = true, owner = owner)
        rule.onNodeWithContentDescription("Delete memory").performScrollTo().performClick(); rule.waitForIdle()
        theJarOpens()
        rule.onNodeWithText("Open your memories").assertDoesNotExist()
        click("Undo")
        rule.onNodeWithText("Open your memories").assertExists()
        assertEquals(emptyList(), notes.deleted)
    }

    @Test
    fun aSlowRenameConfirmedAsTheJarOpensIsStillSentOnce() {
        val gate = CompletableDeferred<Unit>(); jars.gate = gate
        launch("d1", cached = true, owner = owner)
        rule.onNodeWithText("Rename").performScrollTo(); click("Rename")
        rule.onNode(hasSetTextAction()).performTextInput("Goa trip")
        theJarOpens()
        rule.onNodeWithText("Open your memories").assertDoesNotExist()
        click("Save")
        rule.onNodeWithText("Open your memories").assertExists()
        gate.complete(Unit); rule.waitForIdle()
        assertEquals(listOf<String?>("Goa trip"), jars.renamed)
        rule.onNodeWithText("3 memories in Goa trip").assertExists()
        rule.onNodeWithText("Open your memories").assertExists()
    }

    @Test
    fun aSlowLeaveConfirmedAsTheJarOpensIsStillSentOnceAndEndsOnHome() {
        val gate = CompletableDeferred<Unit>(); jars.gate = gate
        launch("d1", cached = true, owner = owner)
        rule.onNodeWithText("Leave").performScrollTo(); click("Leave")
        theJarOpens()
        rule.onAllNodesWithText("Leave").onLast().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Open your memories").assertExists()
        gate.complete(Unit); rule.waitForIdle()
        assertEquals(listOf("d1"), jars.left)
        rule.onNodeWithText("Make your first jar").assertExists()
    }

    @Test
    fun aSlowLeaveThatEndsAfterMovingOnKeepsThePersonWhereTheyAre() {
        val gate = CompletableDeferred<Unit>(); jars.gate = gate
        jars.homeJars = listOf(homeJar(null))
        launch("d1", cached = true)
        confirmLeave()
        systemBack()
        click("Profile")
        rule.onNodeWithText("Sign out").assertExists()
        gate.complete(Unit); rule.waitForIdle()
        assertEquals(listOf("d1"), jars.left)
        rule.onNodeWithText("Sign out").assertExists()
    }

    @Test
    fun aSlowLeaveThatEndsOnHomeTakesTheJarOffTheList() {
        val gate = CompletableDeferred<Unit>(); jars.gate = gate
        jars.homeJars = listOf(homeJar(null))
        launch("d1", cached = true)
        confirmLeave()
        systemBack()
        rule.onNodeWithText("Invite your friend").assertExists()
        gate.complete(Unit); rule.waitForIdle()
        rule.onNodeWithText("Invite your friend").assertDoesNotExist()
    }

    @Test
    fun aFailedLeaveStaysOnTheJarAndSaysSo() {
        jars.up = true; notes.editable = emptyList()
        launch("d1", cached = true)
        rule.onNodeWithText("No signal. Try again when you're back online.").assertDoesNotExist()
        confirmLeave()
        rule.onNodeWithText("No signal. Try again when you're back online.").assertExists()
        rule.onNodeWithText("Add a memory").assertExists()
    }

    @Test
    fun aRenameInTheOpenedWeekShowsOnTheOpenedScreenAndTheJar() {
        jars.gate = CompletableDeferred(Unit)
        jars.homeJars = listOf(homeJar(recently))
        launch("d1", cached = true, openedAt = recently)
        click("Go to the jar")
        rename("Goa trip")
        rule.onNodeWithText("Goa trip").assertExists()
        systemBack()
        rule.onNodeWithText("Open your memories").assertExists()
        rule.onNodeWithText("3 memories in Goa trip").assertExists()
        click("Go to the jar")
        rule.onNodeWithText("Add a memory").assertExists()
        rule.onNodeWithText("Goa trip").assertExists()
    }

    @Test
    fun deletingInTheOpenedWeekThenBackShowsOpenedAtOnceAndTheDeleteCompletesOnce() =
        deleteThenBack { rule.onNodeWithContentDescription("Back").performClick(); rule.waitForIdle() }

    @Test
    fun deletingInTheOpenedWeekThenSystemBackShowsOpenedAtOnceAndTheDeleteCompletesOnce() = deleteThenBack(::systemBack)

    private fun deleteThenBack(back: () -> Unit) {
        jars.up = true
        notes.editable = listOf(EditableNote("n1", "d1", kotlin.time.Clock.System.now() - kotlin.time.Duration.parse("1h")))
        launch("d1", cached = true, openedAt = recently)
        rule.onNodeWithText("Go to the jar").performClick(); rule.waitForIdle()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Sealing in", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Delete memory").performScrollTo().performClick(); rule.waitForIdle()
        back()
        rule.onNodeWithText("Open your memories").assertExists()
        rule.waitUntil(5_000) { notes.deleted.isNotEmpty() }
        rule.waitForIdle()
        assertEquals(listOf("n1"), notes.deleted)
    }
}

private class LiveCircles(private val none: NoCircles = NoCircles()) : CircleRepository by none {
    var list = listOf<Circle>()
    override suspend fun mine() = list
    override suspend fun counts() = list.associate { it.id to 1 }
    override suspend fun create(name: String) = Circle("c9", name, "AB12CD", 7, LocalTime(18, 0), "u1").also { list = list + it }
    override suspend fun members(id: String) = listOf(Member("u1", "Asha", "x"))
}

/** Jars on a server that answers, once [mineGate] or [createGate] lets it. */
private class LiveJars(private val b: NoJars = NoJars()) : JarRepository by b {
    var list = listOf<app.jar.jar.HomeJar>()
    var mineGate: CompletableDeferred<Unit>? = null
    var createGate: CompletableDeferred<Unit>? = null
    /** The next jar is made, but its answer never arrives. */
    var loseAnswer = false
    /** No new jar is made. */
    var refuse = false
    var down = false
    init { b.up = true }
    override suspend fun duos() = list.filter { it.visibility == Visibility.Duo }.map { it.toJar() }
    override suspend fun jar(id: String) = list.first { it.id == id }.toJar()
    override suspend fun mine(): List<app.jar.jar.HomeJar> { mineGate?.await(); if (down) offline(); return list }
    override suspend fun join(code: String): JarJoinResult { make(JarKind.Letters, Visibility.Duo, "Letters to us", "d7", code = code); return JarJoinResult.Joined }
    private suspend fun make(kind: JarKind, v: Visibility, name: String, id: String, circleId: String? = null, code: String? = null): Jar {
        createGate?.await()
        if (refuse) offline()
        if (list.none { it.id == id }) list = list + app.jar.jar.HomeJar(id, circleId, null, kind, v, name, code, "u1", memberCount = 1, droppedCount = 0, myDropped = false, nextOpening = kotlin.time.Instant.fromEpochSeconds(1_900_000_000))
        if (loseAnswer) { loseAnswer = false; offline() }
        return list.first { it.id == id }.toJar()
    }
    override suspend fun create(circleId: String?, kind: JarKind, visibility: Visibility, name: String, id: String) = make(kind, visibility, name, id, circleId)
    override suspend fun createDuo(kind: JarKind, friendId: String?, name: String, id: String) = make(kind, Visibility.Duo, name, id, code = "QR56ST")
}

/** Starting a jar in the whole app, on a network that is slow or loses an answer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h873dp")
class StartJarInAppTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val restore = androidx.compose.ui.test.junit4.StateRestorationTester(rule)
    private val jars = LiveJars()
    private val circles = LiveCircles()
    private val auth = OfflineAuth()
    private val store = Store()
    private val invite = MutableStateFlow<app.jar.jar.Invite?>(null)

    private fun launch() {
        store.put("profile.cache", Json.encodeToString(Profile.serializer(), Profile("u1", "Asha")))
        val graph = AppGraph(
            auth = auth, store = store, googleIdToken = { null }, circles = circles, jars = jars, notes = NoNotes(), drafts = NoDrafts, share = {},
            invite = invite, backHandler = { enabled, onBack -> androidx.activity.compose.BackHandler(enabled, onBack) },
        )
        restore.setContent { App(graph) }
        rule.waitForIdle()
    }
    private fun click(text: String) { rule.onAllNodesWithText(text).onLast().performClick(); rule.waitForIdle() }
    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    private fun name(text: String) { rule.onNode(hasSetTextAction()).performTextInput(text); rule.waitForIdle() }
    private fun startAGroup() {
        rule.onNodeWithText("Start a group").performScrollTo(); click("Start a group"); click("Start a group")
        rule.onNodeWithContentDescription("Group name").performTextInput("Gang"); click("Start group")
    }
    private fun there(text: String) = rule.onNodeWithText(text).assertExists()
    private fun notThere(text: String) = rule.onNodeWithText(text).assertDoesNotExist()

    @Test
    fun theFirstJarIsOnHomeAtOnceOnASlowNetwork() {
        launch(); click("Make your first jar"); name("Diary"); click("Just for me")
        val gate = CompletableDeferred<Unit>(); jars.mineGate = gate
        click("Start Diary"); back()
        notThere("Make your first jar"); there("Diary")
    }

    @Test
    fun aJarStartedWhileLeavingTheScreenStillComesToHome() {
        launch(); click("Make your first jar"); name("Diary"); click("Just for me")
        val gate = CompletableDeferred<Unit>(); jars.createGate = gate
        click("Start Diary"); back(); gate.complete(Unit); rule.waitForIdle()
        there("Diary"); there("New jar")
    }

    @Test
    fun aLostAnswerAfterLeavingTheScreenStillShowsTheJarOnHome() {
        launch(); click("Make your first jar"); name("Diary"); click("Just for me")
        val gate = CompletableDeferred<Unit>(); jars.createGate = gate; jars.loseAnswer = true
        click("Start Diary"); back(); gate.complete(Unit); rule.waitForIdle()
        there("Diary")
    }

    @Test
    fun aJarThatCouldNotStartAfterLeavingTheScreenIsSaidOnHomeOnceThatIsSure() {
        launch(); click("Make your first jar"); name("Diary"); click("Just for me")
        val gate = CompletableDeferred<Unit>(); jars.createGate = gate; jars.refuse = true; jars.down = true
        click("Start Diary"); back(); gate.complete(Unit); rule.waitForIdle()
        notThere("Diary was not started") // it may still have been made
        jars.down = false
        click("Profile"); click("Home")
        there("Diary was not started"); there("Make your first jar")
    }

    @Test
    fun aJarThatCouldNotStartWhileItsFormIsThereIsOnlySaidThere() {
        launch(); click("Make your first jar"); name("Diary"); click("Just for me"); jars.refuse = true
        click("Start Diary"); there("No signal. Try again when you're back online."); back()
        notThere("Diary was not started")
    }

    @Test
    fun aJarJoinedWhenHomeHasJarsIsAwaitedWithOnePlaceholder() {
        launch(); click("Make your first jar"); name("Diary"); click("Just for me"); click("Start Diary"); back(); there("Diary")
        invite.value = app.jar.jar.Invite.Duo("XY34ZW"); rule.waitForIdle()
        val gate = CompletableDeferred<Unit>(); jars.mineGate = gate
        click("Join the jar")
        there("Diary"); rule.onNodeWithContentDescription("Loading your jars").assertExists()
        gate.complete(Unit); rule.waitForIdle()
        there("Letters to us"); rule.onNodeWithContentDescription("Loading your jars").assertDoesNotExist()
    }

    @Test
    fun aGroupJustStartedIsNotPickedForTheNextJar() {
        launch(); click("Make your first jar"); name("Goa"); startAGroup(); back(); click("Start Goa"); back()
        click("New jar"); rule.onNodeWithText("Gang").assertIsNotSelected()
        rule.onNodeWithText("Just for me").assertIsNotSelected()
    }

    @Test
    fun aJarJoinedOnASlowNetworkIsAwaitedWithPlaceholders() {
        launch(); there("Make your first jar")
        invite.value = app.jar.jar.Invite.Duo("XY34ZW"); rule.waitForIdle()
        val gate = CompletableDeferred<Unit>(); jars.mineGate = gate
        click("Join the jar")
        notThere("Make your first jar"); rule.onNodeWithContentDescription("Loading your jars").assertExists()
        gate.complete(Unit); rule.waitForIdle()
        there("Letters to us")
    }

    @Test
    fun aLostAnswerThenTheSameButtonMakesOneJar() {
        launch(); click("Make your first jar"); name("Diary"); click("Just for me")
        jars.loseAnswer = true
        click("Start Diary"); there("No signal. Try again when you're back online.")
        restore.emulateSavedInstanceStateRestore(); rule.waitForIdle() // the app was killed in between
        click("Start Diary")
        assertEquals(1, jars.list.size)
    }

    @Test
    fun theNameSurvivesStartingAGroupLookingAtItsPeopleAndTheAppBeingKilled() {
        launch(); click("Make your first jar"); name("Goa"); startAGroup()
        click("Gang"); there("Jars in this group")
        restore.emulateSavedInstanceStateRestore(); rule.waitForIdle()
        there("Jars in this group"); back()
        click("Start Goa")
        assertEquals(listOf("Goa/c9/Beauty"), jars.list.map { "${it.name}/${it.circleId}/${it.kind}" })
    }

    @Test
    fun theGroupsOwnStartAJarGoesBackToTheFormAlreadyFilledIn() {
        launch(); click("Make your first jar"); name("Goa"); click("Just for me"); startAGroup()
        click("Gang"); click("Start a jar for this group")
        there("Start Goa"); rule.onNodeWithText("Gang").assertIsSelected()
        back(); there("Make your first jar")
    }

    @Test
    fun aGroupJustStartedIsPickedUnlessSomeoneWas() {
        launch(); click("Make your first jar"); name("Goa"); startAGroup(); back()
        rule.onNodeWithText("Gang").assertIsSelected()
    }

    @Test
    fun aGroupJustStartedDoesNotReplaceAPick() {
        launch(); click("Make your first jar"); name("Goa"); click("Just for me"); startAGroup(); back()
        rule.onNodeWithText("Just for me").assertIsSelected()
    }

    /** The photo picker is another app, and Android may close this one behind it. */
    @Test
    fun aMemoryBeingWrittenSurvivesTheAppBeingClosed() {
        jars.list = listOf(app.jar.jar.HomeJar("d1", null, null, JarKind.Beauty, Visibility.Private, "Diary", null, "u1", memberCount = 1, droppedCount = 0, myDropped = false, nextOpening = kotlin.time.Instant.fromEpochSeconds(1_900_000_000)))
        launch()
        click("What made you smile today?")
        rule.onNodeWithContentDescription("Your memory").performTextInput("my words"); rule.waitForIdle()
        restore.emulateSavedInstanceStateRestore(); rule.waitForIdle()
        there("my words"); back(); there("Close without keeping it?")
    }

    @Test
    fun aNewNameShowsOnHomeAtOnceAndAfterARestart() {
        auth.takesName = true
        launch(); rule.onNodeWithContentDescription("You, Asha. Your profile").assertExists()
        click("Profile"); click("Change how you look")
        rule.onNode(hasSetTextAction()).performTextReplacement("Zoya"); click("Save"); back()
        rule.onNodeWithContentDescription("You, Zoya. Your profile").assertExists()
        assertEquals("Zoya", SessionGate(auth, store, MainScope()).cachedProfile()?.displayName)
    }

    @Test
    fun anAnswerAfterSigningOutIsNotKept() {
        val gate = CompletableDeferred<Unit>(); jars.mineGate = gate
        launch()
        auth.signedInUserId.value = null; rule.waitForIdle()
        gate.complete(Unit); rule.waitForIdle()
        assertEquals(null, store.map["home.cache"])
    }
}
