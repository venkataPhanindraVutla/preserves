package app.jar.note

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import app.jar.jar.HomeJar
import app.jar.jar.Jar
import app.jar.seal.Openings
import app.jar.ui.theme.JarTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class MemDrafts : DraftStore {
    val saved = mutableListOf<NoteDraft>()
    override suspend fun save(d: NoteDraft) { saved += d }
    override suspend fun all() = emptyList<NoteDraft>()
    override suspend fun remove(id: String) {}
    override suspend fun readFile(name: String) = ByteArray(0)
    override suspend fun saveDelete(d: NoteDelete) {}
    override suspend fun deletes() = emptyList<NoteDelete>()
    override suspend fun removeDelete(id: String) {}
    override suspend fun clear() {}
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h873dp")
class DropNoteSheetTest {
    @get:Rule val rule = createComposeRule()
    private val now = Openings.start + 1.hours
    private val taps = mutableListOf<String>()
    private val drafts = MemDrafts()
    private var seconds by mutableStateOf<Int?>(null)
    private var moved: ((Double, Double) -> Unit)? = null
    private val media = NoteMedia(
        photo = { _, onFile -> PhotoPick(pick = { onFile("photo.jpg") }) },
        voice = { _, onFile -> VoicePick(seconds, record = { if (seconds == null) seconds = 5 else { seconds = null; onFile("voice.m4a") } }, hear = { taps += "hear" }) },
        place = { _, _, onMove, modifier -> moved = onMove; Box(modifier) { Text("A MAP") } },
    )

    private fun model(vis: Visibility = Visibility.Private, kind: JarKind = JarKind.Beauty) = DropNoteModel(Jar("j1", "c1", kind, vis), drafts, {}, Clock.System, "u1")
    private val goes = Goes("j1", "Little joys", "Just you", 3)
    private var back: (() -> Unit)? = null

    private fun show(editor: NoteEditor, offline: Boolean = false, editing: Boolean = false, jars: List<HomeJar> = emptyList(), onMove: (HomeJar) -> Unit = {}) = rule.setContent {
        JarTheme {
            DropNoteSheet(editor, media, goes, offline, editing, { taps += "close $it" }, jars, now, onMove, backHandler = { on, b -> SideEffect { if (on) back = b } })
        }
    }
    private fun click(text: String) { rule.onNodeWithText(text).performClick(); rule.waitForIdle() }
    private fun press(description: String) { rule.onNodeWithContentDescription(description).performScrollTo().performClick(); rule.waitForIdle() }

    /** Whatever the jar was once for, one memory holds all of it. */
    @Test
    fun oneMemoryInAnyOldJarHoldsWordsPhotoVoiceSongAndPlace() {
        val m = model(kind = JarKind.Songs); show(m)
        rule.onNodeWithContentDescription("Your memory").performTextInput("The sea")
        click("Photo"); rule.onNodeWithContentDescription("Photo added").assertExists()
        click("Voice"); rule.onNodeWithText("Recording 0:05").assertExists()
        rule.onNodeWithText("Keep it").assertIsNotEnabled() // not while it records
        click("Stop")
        click("Song"); rule.onNodeWithContentDescription("Paste a song or any link").performTextInput("https://open.spotify.com/track/1")
        click("Place"); rule.onNodeWithText("Where was it?").assertExists()
        rule.runOnIdle { moved!!(15.5, 73.8) }
        rule.onNodeWithContentDescription("What is this place called?").performTextInput("Goa")
        click("Add this place"); rule.onNodeWithText("Goa").performScrollTo().assertIsDisplayed()
        click("Keep it")
        val d = drafts.saved.single()
        assertEquals(listOf("The sea", "photo.jpg", "voice.m4a", "https://open.spotify.com/track/1", "Goa", 15.5, 73.8), listOf(d.body, d.photoFile, d.voiceFile, d.linkUrl, d.placeName, d.lat, d.lng))
    }

    @Test
    fun eachThingAddedCanBeTakenAwayAgain() {
        val m = model().also { it.attachPhoto("p"); it.attachVoice("v"); it.setLink("https://x.com"); it.setPlace("Goa", 1.0, 2.0) }
        show(m)
        press("Play the voice"); assertEquals(listOf("hear"), taps)
        listOf("Remove the photo", "Remove the voice", "Remove the song", "Remove the place").forEach(::press)
        assertEquals(listOf(null, null, null, null, null), m.state.value.draft.let { listOf(it.photoFile, it.voiceFile, it.linkUrl, it.placeName, it.lat) })
        rule.onNodeWithContentDescription("Paste a song or any link").assertDoesNotExist()
    }

    /** What a song app shares has its own words around the link. */
    @Test
    fun onlyTheLinkIsKeptOfWhatASongAppCopies() {
        val m = model(); show(m); click("Song")
        rule.onNodeWithContentDescription("Paste a song or any link").performTextInput("Listen to this https://youtu.be/abc?si=1 on YouTube")
        assertEquals("https://youtu.be/abc?si=1", m.state.value.draft.linkUrl)
    }

    @Test
    fun aHalfFilledPlaceSaysWhatIsMissingAndLosesNothing() {
        val m = model(); show(m); rule.onNodeWithContentDescription("Your memory").performTextInput("my words")
        click("Place"); rule.onNodeWithContentDescription("What is this place called?").performTextInput("Goa")
        click("Add this place"); rule.onNodeWithText("Put the pin on the spot and give it a name.").assertExists()
        rule.onNodeWithText("Goa").assertExists()
        rule.runOnIdle { moved!!(15.5, 73.8) }
        rule.onNodeWithText("Put the pin on the spot and give it a name.").assertDoesNotExist()
        click("Add this place")
        assertEquals("my words" to "Goa", m.state.value.draft.let { it.body to it.placeName })
    }

    @Test
    fun leavingThePlaceStepKeepsThePlaceThatWasThere() {
        val m = model().also { it.setPlace("Goa", 1.0, 2.0) }; show(m)
        rule.onNodeWithText("Goa").performScrollTo(); click("Goa")
        rule.onNode(hasSetTextAction() and androidx.compose.ui.test.hasText("Goa")).performTextReplacement("Nowhere"); rule.runOnIdle { moved!!(9.0, 9.0) }
        rule.runOnIdle { back!!() }
        rule.onNodeWithText("Where was it?").assertDoesNotExist()
        assertEquals(Triple("Goa", 1.0, 2.0), m.state.value.draft.let { Triple(it.placeName, it.lat, it.lng) })
    }

    /** Nothing written goes without asking, whichever way it is closed. */
    @Test
    fun closingAsksOnlyWhenSomethingWouldBeLost() {
        val m = model(); show(m)
        rule.onNodeWithContentDescription("Close").performClick(); assertEquals(listOf("close false"), taps)
        taps.clear(); assertEquals(null, back)
        rule.onNodeWithContentDescription("Your memory").performTextInput("my words"); rule.waitForIdle()
        rule.onNodeWithContentDescription("Close").performClick()
        rule.onNodeWithText("Close without keeping it?").assertExists(); assertEquals(emptyList(), taps)
        click("Stay here"); rule.onNodeWithText("my words").assertExists()
        rule.onNodeWithContentDescription("Close").performClick(); click("Close anyway"); assertEquals(listOf("close false"), taps)
    }

    @Test
    fun touchesOnThePlacePageStayThere() {
        val m = model(); show(m, jars = others); click("Place")
        val page = rule.onNodeWithText("Where was it?").fetchSemanticsNode().boundsInRoot
        rule.onRoot().performTouchInput { for (x in listOf(0.5f, 0.7f, 0.9f)) for (dy in 0..60 step 10) click(Offset(width * x, page.top + dy)); for (dy in 1..40) click(Offset(width / 2f, height - dy.toFloat())) }
        rule.waitForIdle()
        rule.onNodeWithText("Where was it?").assertExists(); rule.onNodeWithText("This goes in").assertDoesNotExist()
        assertEquals(null, m.state.value.problem); assertTrue(drafts.saved.isEmpty())
    }

    @Test
    fun problemMessageShown() {
        val msg = mapOf(
            DraftProblem.Empty to "Write a word, or add a photo, voice, song or place first.",
            DraftProblem.TooLong to "That's too long for one memory.",
            DraftProblem.BadLink to "That link needs to start with http:// or https://.",
            DraftProblem.NeedsPlace to "Put the pin on the spot and give it a name.",
        )
        assertEquals(DraftProblem.entries.toSet(), msg.keys)
        var current by mutableStateOf<NoteEditor>(model())
        rule.setContent { JarTheme { DropNoteSheet(current, media, goes, onClose = {}) } }
        for ((problem, text) in msg) {
            val m = model()
            when (problem) {
                DraftProblem.Empty -> Unit
                DraftProblem.TooLong -> m.setBody("x".repeat(MAX_BODY + 1))
                DraftProblem.BadLink -> m.setLink("ftp://x")
                DraftProblem.NeedsPlace -> m.setPlace("Goa", null, null)
            }
            runBlocking { m.submit() }
            assertEquals(problem, m.state.value.problem)
            current = m
            rule.waitForIdle()
            rule.onNodeWithText(text).assertIsDisplayed()
        }
    }

    private val others = listOf("j1" to "Little joys", "j2" to "Goa").map { (id, n) -> HomeJar(id, null, null, JarKind.Beauty, if (id == "j1") Visibility.Private else Visibility.Duo, n, memberCount = 2, droppedCount = 0, myDropped = false, nextOpening = Openings.next(now), partnerName = "Priya") }

    @Test
    fun itCanGoInAnotherJarBeforeItIsKept() {
        val m = model(); val to = mutableListOf<String>(); show(m, jars = others, onMove = { to += it.id; m.moveTo(it.toJar()) })
        rule.onNodeWithText("Only you will read it.", substring = true).assertExists()
        click("Little joys")
        rule.onNodeWithText("With Priya").assertExists()
        click("Goa")
        assertEquals(listOf("j2"), to); assertEquals("j2", m.state.value.draft.jarId)
        // Who will read it changed too.
        rule.onNodeWithText("Signed with your name.", substring = true).assertExists()
    }

    @Test
    fun aMemoryBeingChangedStaysInItsJar() {
        show(model(), editing = true, jars = others); click("Little joys")
        rule.onNodeWithText("This goes in").assertDoesNotExist()
    }

    @Test
    fun theJarItIsInIsMarked() {
        show(model(), jars = others); click("Little joys")
        rule.onNode(androidx.compose.ui.test.hasText("Little joys") and androidx.compose.ui.test.isSelectable()).assertIsSelected()
    }

    @Test
    fun offlineEditSaysConnect() {
        show(model().also { it.setBody("hi") }, offline = true, editing = true)
        rule.onNodeWithText("Connect to edit").assertExists()
        rule.onNodeWithText("Save changes").assertIsNotEnabled()
    }

    @Test
    fun sealLineNamesTheOpening() {
        show(model())
        rule.onNodeWithText("You can change it for 24 hours. Then it's sealed until 31 December, 8 pm, even from you.", substring = true).assertExists()
    }

    /** The count is not there to be filled: it shows only when the room runs out. */
    @Test
    fun theCountShowsOnlyNearTheEnd() {
        val m = model().also { it.setBody("x".repeat(300)) }; show(m)
        rule.onNodeWithText("$MAX_BODY", substring = true).assertDoesNotExist()
        m.setBody("x".repeat(MAX_BODY - 100)); rule.waitForIdle()
        rule.onNodeWithText("${MAX_BODY - 100} / $MAX_BODY").assertExists()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun keepingAndAddingStayOnScreenAtTheLargestText() {
        show(model(), jars = others)
        listOf("Keep it", "Photo", "Voice", "Song", "Place").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.onNodeWithText("Keep it").assertIsEnabled()
    }
}
