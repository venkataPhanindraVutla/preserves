package app.jar.jar

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.jar.note.DropResult
import app.jar.note.EditableNote
import app.jar.note.NoteDraft
import app.jar.note.NoteRepository
import app.jar.note.JarKind
import app.jar.note.OpenedNote
import app.jar.note.VoicePlayer
import app.jar.note.Visibility
import app.jar.ui.theme.JarTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val openedAt = Instant.parse("2026-12-31T14:30:00Z")
private val now = openedAt + 1.hours
// A real 1 x 1 PNG.
private val PNG = java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==")

private class FakeNotes : NoteRepository {
    var opened = listOf<OpenedNote>()
    var openedFails: Exception? = null
    var openedGate: CompletableDeferred<Unit>? = null
    val files = mutableMapOf<String, ByteArray>()
    val mediaGates = mutableMapOf<String, CompletableDeferred<Unit>>()
    val mediaCalls = mutableListOf<String>()
    override suspend fun opened(jarId: String, openedAt: Instant): List<OpenedNote> { openedGate?.await(); openedFails?.let { throw it }; return opened }
    override suspend fun media(bucket: String, path: String): ByteArray {
        mediaCalls += "$bucket/$path"; mediaGates["$bucket/$path"]?.await()
        return files["$bucket/$path"] ?: throw java.io.IOException("no signal")
    }
    override suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray) {}
    override suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?) = DropResult.Dropped
    override suspend fun editable(jarId: String) = emptyList<EditableNote>()
    override suspend fun update(n: EditableNote) = true
    override suspend fun delete(n: EditableNote) {}
    override suspend fun removeMedia(bucket: String, path: String) {}
    override fun userId() = "u1"
}

private class FakeVoice(var starts: Boolean = true) : VoicePlayer {
    var plays = 0
    var stops = 0
    var done: (() -> Unit)? = null
    var playGate: CompletableDeferred<Unit>? = null
    override suspend fun play(bytes: ByteArray, onDone: () -> Unit): Boolean { playGate?.await(); if (!starts) return false; plays++; done = onDone; return true }
    override fun stop() { stops++; done = null }
}

private fun note(i: Int, who: String = "p", name: String? = "Priya", body: String? = "words $i", photo: String? = null, voice: String? = null, link: String? = null, place: String? = null) =
    OpenedNote("n$i", who, Instant.parse("2026-12-20T10:00:00Z") + i.hours, body, link, place, photo, voice, name)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenedScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val circle = HomeJar("j1", "c1", "Sunday Gang", JarKind.Worries, Visibility.Circle, memberCount = 5, droppedCount = 5, myDropped = true, nextOpening = openedAt + 100.hours, openedAt = openedAt, openedCount = 3)
    private val notes = FakeNotes().apply { opened = listOf(note(1), note(2, "u1", "Asha"), note(3, "gone", null)) }
    private val voice = FakeVoice()
    private var backs = 0
    private var gone = 0
    private val opened = mutableListOf<String>()

    private fun show(
        jar: HomeJar = circle, at: Instant = now, uri: UriHandler = object : UriHandler { override fun openUri(uri: String) { opened += uri } },
        owner: LifecycleOwner = rule.activity, fontScale: Float = 1f,
    ) {
        rule.setContent {
            JarTheme {
                CompositionLocalProvider(LocalUriHandler provides uri, LocalLifecycleOwner provides owner, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    OpenedScreen(jar, "u1", at, notes, voice, { backs++ }, { gone++ }, { enabled, onBack -> BackHandler(enabled, onBack) }, seed = { 7 })
                }
            }
        }
        rule.waitForIdle()
    }

    private fun systemBack() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    private fun click(text: String) { rule.onNodeWithText(text).performClick(); rule.waitForIdle() }

    @Test
    fun headerCountsAndNames() {
        show()
        rule.onNodeWithText("OPENED 31 DECEMBER, 8 PM").assertExists()
        rule.onNodeWithText("Worries").assertExists()
        rule.onNodeWithText("Sunday Gang · 3 notes from 3 people").assertExists()
        rule.onNodeWithText("Priya 1").assertExists()
        rule.onNodeWithText("You 1").assertExists()
        rule.onNodeWithText("A friend 1").assertExists()
        rule.onNodeWithText("Who wrote").assertExists()
        rule.onNodeWithText("New notes now go toward 30 June 2027.").assertExists()
    }

    @Test
    fun aNamedJarShowsItsNameAsTheTitle() {
        show(circle.copy(name = "Our year"))
        rule.onNodeWithText("Our year").assertExists()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aLongNameStaysOnOneLineWithItsCount() {
        notes.opened = listOf(note(1, "u1", "Asha"), note(2, "p", "Venkataphanindra"))
        show()
        fun height(t: String) = rule.onNodeWithText(t).fetchSemanticsNode().size.height
        assertEquals(height("You 1"), height("Venkataphanindra 1"))
    }

    @Test
    fun duoAndPrivateLinesReadInTheSingular() {
        notes.opened = listOf(note(1, "p", "Priya"))
        show(circle.copy(visibility = Visibility.Duo, circleId = null, circleName = null, partnerName = "Priya"))
        rule.onNodeWithText("With Priya · 1 note from 1 person").assertExists()
    }

    @Test
    fun aPrivateJarHidesWhoWroteAndSaysOnlyYou() {
        notes.opened = listOf(note(1, "u1", "Asha"), note(2, "u1", "Asha"))
        show(circle.copy(visibility = Visibility.Private, circleId = null, circleName = null))
        rule.onNodeWithText("Only you · 2 notes").assertExists()
        rule.onNodeWithText("Who wrote").assertDoesNotExist()
    }

    @Test
    fun manyPeopleAllStayReachable() {
        notes.opened = (1..10).map { note(it, "p$it", "Person$it") }
        show()
        rule.onNodeWithText("Sunday Gang · 10 notes from 10 people").assertExists()
        rule.onNodeWithText("Person10 1").assertExists()
    }

    @Test
    fun loadingShowsTheTitleWithNoButtonsEnabled() {
        notes.openedGate = CompletableDeferred()
        show()
        rule.onNodeWithText("Worries").assertExists()
        rule.onNodeWithText("Start reading").assertIsNotEnabled()
        rule.onNodeWithText("Read in shuffled order").assertIsNotEnabled()
        rule.onNodeWithText("Go to the jar").assertIsEnabled()
        rule.onNodeWithText("Sunday Gang").assertExists()
    }

    @Test
    fun aFailedLoadShowsAMessageAndRetry() {
        notes.openedFails = IllegalStateException("offline")
        show()
        rule.onNodeWithText("Couldn't load the notes.").assertExists()
        rule.onNodeWithText("Go to the jar").assertIsEnabled()
        notes.openedFails = null
        rule.onNodeWithText("Try again").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Couldn't load the notes.").assertDoesNotExist()
        rule.onNodeWithText("Start reading").assertIsEnabled()
    }

    @Test
    fun goToTheJarOpensTheJarAndBackIsTheCallers() {
        show()
        rule.onNodeWithText("Go to the jar").assertHeightIsAtLeast(48.dp)
        click("Go to the jar")
        assertEquals(1, gone)
        rule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, backs)
    }

    @Test
    fun readingStartsAtTheFirstNoteAndWalksToTheEnd() {
        show()
        click("Start reading")
        rule.onNodeWithText("Note 1 of 3").assertExists()
        rule.onNodeWithText("words 1").assertExists()
        rule.onNodeWithText("FROM PRIYA").assertExists()
        rule.onNodeWithText("20 DEC").assertExists()
        rule.onNodeWithContentDescription("Previous note").assertIsNotEnabled()
        click("Unfold the next one")
        rule.onNodeWithText("Note 2 of 3").assertExists()
        rule.onNodeWithText("FROM YOU").assertExists()
        rule.onNodeWithContentDescription("Previous note").assertIsEnabled()
        click("Unfold the next one")
        rule.onNodeWithText("FROM A FRIEND").assertExists()
        rule.onNodeWithText("Unfold the next one").assertDoesNotExist()
        click("Back to the jar")
        rule.onNodeWithText("Start reading").assertExists()
        rule.onNodeWithText("Note 3 of 3").assertDoesNotExist()
        assertEquals(0, backs)
    }

    @Test
    fun previousGoesBack() {
        show()
        click("Start reading"); click("Unfold the next one")
        rule.onNodeWithContentDescription("Previous note").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Note 1 of 3").assertExists()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun largeTextKeepsTheWholeOpenedDateInTheReader() {
        show(fontScale = 1.5f)
        click("Start reading")
        val out = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("OPENED 31 DECEMBER").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(out) }
        assertEquals(false, out.single().hasVisualOverflow)
        assertEquals(TextAlign.Center, out.single().layoutInput.style.textAlign)
    }

    @Test
    fun theNotePositionIsAnnouncedWhenItChanges() {
        show()
        click("Start reading")
        rule.onNodeWithText("Note 1 of 3").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun readerButtonsAreBigEnough() {
        show()
        click("Start reading")
        rule.onNodeWithContentDescription("Close").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithContentDescription("Shuffle notes").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithContentDescription("Previous note").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun closeAndSystemBackReturnToTheOpenedJar() {
        show()
        click("Start reading")
        rule.onNodeWithContentDescription("Close").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Start reading").assertExists()
        click("Start reading")
        systemBack()
        rule.onNodeWithText("Start reading").assertExists()
        rule.onNodeWithText("Note 1 of 3").assertDoesNotExist()
        assertEquals(0, backs)
    }

    @Test
    fun shuffledReadingShowsEveryNoteOnceFromNoteOne() {
        notes.opened = (1..6).map { note(it) }
        show()
        click("Read in shuffled order")
        val seen = mutableListOf<String>()
        for (i in 1..6) {
            rule.onNodeWithText("Note $i of 6").assertExists()
            seen += (1..6).filter { rule.onAllNodesWithTextCount("words $it") == 1 }.map { "words $it" }
            if (i < 6) click("Unfold the next one")
        }
        assertEquals((1..6).map { "words $it" }.sorted(), seen.sorted())
        click("Back to the jar")
        click("Start reading")
        rule.onNodeWithText("words 1").assertExists()
    }

    @Test
    fun theReadersShuffleButtonStartsAgainAtNoteOne() {
        notes.opened = (1..6).map { note(it) }
        show()
        click("Start reading"); click("Unfold the next one"); click("Unfold the next one")
        rule.onNodeWithContentDescription("Shuffle notes").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Note 1 of 6").assertExists()
    }

    @Test
    fun aNoteWithNoWordsStillShowsItsPlaceAndLink() {
        notes.opened = listOf(note(1, body = null, place = "The pier", link = "https://example.test/a"))
        show()
        click("Start reading")
        rule.onNodeWithText("The pier").assertExists()
        rule.onNodeWithText("https://example.test/a").performClick()
        assertEquals(listOf("https://example.test/a"), opened)
    }

    @Test
    fun aLinkNoAppCanOpenDoesNotCrash() {
        notes.opened = listOf(note(1, link = "https://example.test/a"))
        show(uri = object : UriHandler { override fun openUri(uri: String) = throw android.content.ActivityNotFoundException() })
        click("Start reading")
        rule.onNodeWithText("https://example.test/a").performClick()
        rule.onNodeWithText("words 1").assertExists()
    }

    @Test
    fun onlyWebLinksAreTappable() {
        notes.opened = listOf(note(1, link = "javascript:alert(1)"))
        show()
        click("Start reading")
        rule.onNodeWithText("javascript:alert(1)").performClick()
        assertTrue(opened.isEmpty())
    }

    @Test
    fun aPhotoShowsWholeWithItsDescription() {
        notes.opened = listOf(note(1, photo = "p/n1/photo.jpg"))
        notes.files["photos/p/n1/photo.jpg"] = PNG
        show()
        click("Start reading")
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescriptionCount("Photo from Priya") == 1 }
    }

    @Test
    fun aPhotoFailureShowsRetryAndKeepsTheRestOfTheNote() {
        notes.opened = listOf(note(1, photo = "p/n1/photo.jpg"))
        show()
        click("Start reading")
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount("Couldn't load the photo") == 1 }
        rule.onNodeWithText("words 1").assertExists()
        rule.onNodeWithText("Try again").assertExists()
        notes.files["photos/p/n1/photo.jpg"] = PNG
        click("Try again")
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescriptionCount("Photo from Priya") == 1 }
        rule.onNodeWithText("Couldn't load the photo").assertDoesNotExist()
    }

    @Test
    fun aLatePhotoDoesNotLandOnTheNextNote() {
        notes.opened = listOf(note(1, photo = "p/n1/photo.jpg"), note(2))
        notes.files["photos/p/n1/photo.jpg"] = PNG
        val gate = CompletableDeferred<Unit>().also { notes.mediaGates["photos/p/n1/photo.jpg"] = it }
        show()
        click("Start reading")
        click("Unfold the next one")
        gate.complete(Unit)
        rule.waitForIdle()
        Thread.sleep(300); rule.waitForIdle()
        rule.onNodeWithText("words 2").assertExists()
        assertEquals(0, rule.onAllNodesWithContentDescriptionCount("Photo from Priya"))
        assertEquals(0, rule.onAllNodesWithTextCount("Couldn't load the photo"))
    }

    @Test
    fun voiceIsDownloadedOnPlayThenPlaysAndStops() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1, 2)
        show()
        click("Start reading")
        assertTrue(notes.mediaCalls.isEmpty())
        click("Play")
        rule.waitUntil(5_000) { voice.plays == 1 }
        assertEquals(listOf("voice/p/n1/voice.m4a"), notes.mediaCalls)
        rule.onNodeWithText("Stop").performClick(); rule.waitForIdle()
        assertTrue(voice.stops >= 1)
        rule.onNodeWithText("Play").assertExists()
    }

    @Test
    fun voiceThatFinishesGoesBackToPlay() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1, 2)
        show()
        click("Start reading"); click("Play")
        rule.waitUntil(5_000) { voice.plays == 1 }
        rule.runOnUiThread { voice.done!!() }
        rule.waitForIdle()
        rule.onNodeWithText("Play").assertExists()
    }

    @Test
    fun aVoiceFailureShowsRetryAndKeepsTheNote() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        show()
        click("Start reading"); click("Play")
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount("Couldn't load the voice note") == 1 }
        rule.onNodeWithText("words 1").assertExists()
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1)
        click("Try again")
        rule.waitUntil(5_000) { voice.plays == 1 }
    }

    @Test
    fun aVoiceThatCannotStartIsAFailureToo() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1)
        voice.starts = false
        show()
        click("Start reading"); click("Play")
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount("Couldn't load the voice note") == 1 }
    }

    @Test
    fun playbackStopsWhenTheNoteChangesAndALateDownloadDoesNotPlayOnTheNext() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"), note(2))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1)
        val gate = CompletableDeferred<Unit>().also { notes.mediaGates["voice/p/n1/voice.m4a"] = it }
        show()
        click("Start reading"); click("Play")
        click("Unfold the next one")
        gate.complete(Unit)
        rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle()
        assertEquals(0, voice.plays)
        assertTrue(voice.stops >= 1)
    }

    @Test
    fun playbackStopsWhenTheReaderCloses() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1)
        show()
        click("Start reading"); click("Play")
        rule.waitUntil(5_000) { voice.plays == 1 }
        val before = voice.stops
        rule.onNodeWithContentDescription("Close").performClick(); rule.waitForIdle()
        assertTrue(voice.stops > before)
    }

    @Test
    fun playbackStopsWhenTheAppGoesToTheBackground() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1)
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
            override val lifecycle: Lifecycle get() = registry
        }
        show(owner = owner)
        click("Start reading"); click("Play")
        rule.waitUntil(5_000) { voice.plays == 1 }
        val before = voice.stops
        rule.runOnUiThread { owner.registry.currentState = Lifecycle.State.CREATED }
        rule.waitForIdle()
        assertTrue(voice.stops > before)
        rule.onNodeWithText("Play").assertExists()
    }

    @Test
    fun newNotesLineNamesTheNextOpeningEvenWithAStaleClock() {
        show(at = openedAt - 1.minutes)
        rule.onNodeWithText("New notes now go toward 30 June 2027.").assertExists()
    }

    @Test
    fun stopWhileTheVoiceFileIsBeingWrittenNeverStartsIt() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1)
        val gate = CompletableDeferred<Unit>().also { voice.playGate = it }
        show()
        click("Start reading"); click("Play")
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount("Stop") == 1 }
        click("Stop")
        gate.complete(Unit)
        rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle()
        assertEquals(0, voice.plays)
        rule.onNodeWithText("Play").assertExists()
    }

    private fun headings() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes().size

    @Test
    fun theOpenedScreenAndTheReaderEachHaveOneHeading() {
        show()
        assertEquals(1, headings())
        click("Start reading")
        assertEquals(1, headings())
    }

    @Test
    fun anEmptyResultShowsTheErrorAndRetryNotDeadButtons() {
        notes.opened = emptyList()
        show()
        rule.onNodeWithText("Couldn't load the notes.").assertExists()
        rule.onNodeWithText("Try again").assertExists()
        notes.opened = listOf(note(1))
        rule.onNodeWithText("Try again").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Start reading").assertIsEnabled()
    }

    @Test
    fun backgroundingWhileTheVoiceDownloadsNeverStartsItLater() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1)
        val gate = CompletableDeferred<Unit>().also { notes.mediaGates["voice/p/n1/voice.m4a"] = it }
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
            override val lifecycle: Lifecycle get() = registry
        }
        show(owner = owner)
        click("Start reading"); click("Play")
        rule.runOnUiThread { owner.registry.currentState = Lifecycle.State.CREATED }
        rule.waitForIdle()
        gate.complete(Unit)
        rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle()
        assertEquals(0, voice.plays)
        rule.onNodeWithText("Play").assertExists()
    }

    @Test
    fun tappingPlayTwiceRunsOneDownload() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1)
        val gate = CompletableDeferred<Unit>().also { notes.mediaGates["voice/p/n1/voice.m4a"] = it }
        show()
        click("Start reading"); click("Play")
        rule.onNodeWithText("Loading").performClick()
        gate.complete(Unit)
        rule.waitUntil(5_000) { voice.plays == 1 }
        assertEquals(1, notes.mediaCalls.size)
        assertEquals(1, voice.plays)
    }
}

private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCount(t: String) = onAllNodesWithText(t).fetchSemanticsNodes().size
private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithContentDescriptionCount(t: String) = onAllNodesWithContentDescription(t).fetchSemanticsNodes().size
