package app.jar.jar

import kotlin.time.Duration.Companion.days
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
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
    /** Read in its week, from the jar itself; false from the years already opened. */
    private var here = true
    private val opened = mutableListOf<String>()

    private fun show(
        jar: HomeJar = circle, at: Instant = now, uri: UriHandler = object : UriHandler { override fun openUri(uri: String) { opened += uri } },
        owner: LifecycleOwner = rule.activity, fontScale: Float = 1f,
    ) {
        rule.setContent {
            JarTheme {
                CompositionLocalProvider(LocalUriHandler provides uri, LocalLifecycleOwner provides owner, LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    OpenedScreen(jar, Opening(jar.id, jar.openedAt!!, jar.openedCount), "u1", at, notes, voice, { backs++ }, if (here) ({ gone++ }) else null, { enabled, onBack -> BackHandler(enabled, onBack) }, seed = { 7 })
                }
            }
        }
        rule.waitForIdle()
    }

    private fun systemBack() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    private fun click(text: String) { rule.onNodeWithText(text).performClick(); rule.waitForIdle() }

    @Test
    fun inItsWeekItSaysTheYearIsMadeAndWhoseMemoriesTheseAre() {
        show()
        rule.onNodeWithText("You made it through another year.").assertExists()
        rule.onNodeWithText("3 memories in Worries, from you, Priya and a friend").assertExists()
    }

    /** The same screen any year after. */
    @Test
    fun laterItIsNamedByItsJarAndYearWithNoWayToAJarThatIsElsewhere() {
        here = false
        show(circle.copy(name = "Our moments"), at = now + 400.days)
        rule.onNodeWithText("Our moments, 2026").assertExists()
        rule.onNodeWithText("3 memories in Our moments, from you, Priya and a friend").assertExists()
        rule.onNodeWithText("Go to the jar").assertDoesNotExist()
        rule.onNodeWithText("You made it through another year.").assertDoesNotExist()
        click("Open your memories"); rule.onNodeWithText("words 1").assertExists()
    }

    @Test
    fun oneMemoryFromOneFriendReadsInTheSingular() {
        notes.opened = listOf(note(1, "p", "Priya"))
        show(circle.copy(visibility = Visibility.Duo, circleId = null, circleName = null, partnerName = "Priya"))
        rule.onNodeWithText("1 memory in Worries, from Priya").assertExists()
    }

    @Test
    fun aPrivateJarNamesNobody() {
        notes.opened = listOf(note(1, "u1", "Asha"), note(2, "u1", "Asha"))
        show(circle.copy(visibility = Visibility.Private, circleId = null, circleName = null))
        rule.onNodeWithText("2 memories in Worries").assertExists()
    }

    @Test
    fun manyPeopleAreCountedNotListed() {
        notes.opened = (1..10).map { note(it, "p$it", "Person$it") }
        show()
        rule.onNodeWithText("10 memories in Worries, from 10 people").assertExists()
    }

    @Test
    fun loadingShowsTheTitleWithNoButtonsEnabled() {
        notes.openedGate = CompletableDeferred()
        show()
        rule.onNodeWithText("3 memories in Worries").assertExists() // as many as Home said
        rule.onNodeWithText("Open your memories").assertIsNotEnabled()
        rule.onNodeWithText("Go to the jar").assertIsEnabled()
    }

    @Test
    fun aFailedLoadShowsAMessageAndRetry() {
        notes.openedFails = IllegalStateException("offline")
        show()
        rule.onNodeWithText("Couldn't load the memories.").assertExists()
        rule.onNodeWithText("Go to the jar").assertIsEnabled()
        notes.openedFails = null
        rule.onNodeWithText("Try again").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Couldn't load the memories.").assertDoesNotExist()
        rule.onNodeWithText("Open your memories").assertIsEnabled()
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
        click("Open your memories")
        rule.onNodeWithText("1 of 3").assertExists()
        rule.onNodeWithText("words 1").assertExists()
        rule.onNodeWithText("From Priya").assertExists()
        rule.onNodeWithText("20 December").assertExists()
        rule.onNodeWithContentDescription("Previous memory").assertIsNotEnabled()
        click("Next memory")
        rule.onNodeWithText("2 of 3").assertExists()
        rule.onNodeWithText("From you").assertExists()
        rule.onNodeWithContentDescription("Previous memory").assertIsEnabled()
        click("Next memory")
        rule.onNodeWithText("From a friend").assertExists()
        rule.onNodeWithText("Next memory").assertDoesNotExist()
        click("Back to the jar")
        rule.onNodeWithText("Open your memories").assertExists()
        rule.onNodeWithText("3 of 3").assertDoesNotExist()
        assertEquals(0, backs)
    }

    @Test
    fun previousGoesBack() {
        show()
        click("Open your memories"); click("Next memory")
        rule.onNodeWithContentDescription("Previous memory").performClick(); rule.waitForIdle()
        rule.onNodeWithText("1 of 3").assertExists()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun theWayInAndOnIsOnScreenAtTheLargestText() {
        show(fontScale = 2f)
        rule.onNodeWithText("Go to the jar").assertIsDisplayed()
        rule.onNodeWithText("Open your memories").assertIsDisplayed()
        click("Open your memories")
        listOf("Next memory", "From Priya", "1 of 3").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun theNotePositionIsAnnouncedWhenItChanges() {
        show()
        click("Open your memories")
        rule.onNodeWithText("1 of 3").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun readerButtonsAreBigEnough() {
        show()
        click("Open your memories")
        rule.onNodeWithContentDescription("Close").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithContentDescription("Shuffle the memories").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithContentDescription("Previous memory").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun closeAndSystemBackReturnToTheOpenedJar() {
        show()
        click("Open your memories")
        rule.onNodeWithContentDescription("Close").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Open your memories").assertExists()
        click("Open your memories")
        systemBack()
        rule.onNodeWithText("Open your memories").assertExists()
        rule.onNodeWithText("1 of 3").assertDoesNotExist()
        assertEquals(0, backs)
    }

    @Test
    fun shuffledReadingShowsEveryNoteOnceFromNoteOne() {
        notes.opened = (1..6).map { note(it) }
        show()
        click("Open your memories")
        rule.onNodeWithContentDescription("Shuffle the memories").performClick(); rule.waitForIdle()
        val seen = mutableListOf<String>()
        for (i in 1..6) {
            rule.onNodeWithText("$i of 6").assertExists()
            seen += (1..6).filter { rule.onAllNodesWithTextCount("words $it") == 1 }.map { "words $it" }
            if (i < 6) click("Next memory")
        }
        assertEquals((1..6).map { "words $it" }.sorted(), seen.sorted())
        click("Back to the jar")
        click("Open your memories")
        rule.onNodeWithText("words 1").assertExists()
    }

    @Test
    fun theReadersShuffleButtonStartsAgainAtNoteOne() {
        notes.opened = (1..6).map { note(it) }
        show()
        click("Open your memories"); click("Next memory"); click("Next memory")
        rule.onNodeWithContentDescription("Shuffle the memories").performClick(); rule.waitForIdle()
        rule.onNodeWithText("1 of 6").assertExists()
    }

    @Test
    fun aMemoryWithNoWordsStillShowsItsPlaceAndLink() {
        notes.opened = listOf(note(1, body = null, place = "The pier", link = "https://www.example.test/a"))
        show()
        click("Open your memories")
        rule.onNodeWithText("The pier").assertExists()
        // Where it goes is there to read before it is tapped.
        rule.onNodeWithText("Open the link").assert(hasText("example.test")).performClick()
        assertEquals(listOf("https://www.example.test/a"), opened)
    }

    @Test
    fun aSongIsCalledOneAndOnlyFromASongApp() {
        notes.opened = listOf(note(1, link = "https://open.spotify.com/track/1"), note(2, link = "https://notspotify.com/track/1"))
        show()
        click("Open your memories"); click("Play the song")
        assertEquals(listOf("https://open.spotify.com/track/1"), opened)
        click("Next memory"); rule.onNodeWithText("Open the link").assertExists()
    }

    @Test
    fun aLinkNoAppCanOpenDoesNotCrash() {
        notes.opened = listOf(note(1, link = "https://example.test/a"))
        show(uri = object : UriHandler { override fun openUri(uri: String) = throw android.content.ActivityNotFoundException() })
        click("Open your memories"); click("Open the link")
        rule.onNodeWithText("words 1").assertExists()
    }

    @Test
    fun onlyWebLinksAreTappable() {
        notes.opened = listOf(note(1, link = "javascript:alert(1)"))
        show()
        click("Open your memories")
        rule.onNodeWithText("javascript:alert(1)").performClick()
        assertTrue(opened.isEmpty())
    }

    @Test
    fun aPhotoShowsWholeWithItsDescription() {
        notes.opened = listOf(note(1, photo = "p/n1/photo.jpg"))
        notes.files["photos/p/n1/photo.jpg"] = PNG
        show()
        click("Open your memories")
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescriptionCount("Photo from Priya") == 1 }
    }

    @Test
    fun aPhotoFailureShowsRetryAndKeepsTheRestOfTheNote() {
        notes.opened = listOf(note(1, photo = "p/n1/photo.jpg"))
        show()
        click("Open your memories")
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
        click("Open your memories")
        click("Next memory")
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
        click("Open your memories")
        assertTrue(notes.mediaCalls.isEmpty())
        click("Play the voice")
        rule.waitUntil(5_000) { voice.plays == 1 }
        assertEquals(listOf("voice/p/n1/voice.m4a"), notes.mediaCalls)
        rule.onNodeWithText("Stop the voice").performClick(); rule.waitForIdle()
        assertTrue(voice.stops >= 1)
        rule.onNodeWithText("Play the voice").assertExists()
    }

    @Test
    fun voiceThatFinishesGoesBackToPlay() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1, 2)
        show()
        click("Open your memories"); click("Play the voice")
        rule.waitUntil(5_000) { voice.plays == 1 }
        rule.runOnUiThread { voice.done!!() }
        rule.waitForIdle()
        rule.onNodeWithText("Play the voice").assertExists()
    }

    @Test
    fun aVoiceFailureShowsRetryAndKeepsTheNote() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        show()
        click("Open your memories"); click("Play the voice")
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount("Couldn't load the voice") == 1 }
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
        click("Open your memories"); click("Play the voice")
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount("Couldn't load the voice") == 1 }
    }

    @Test
    fun playbackStopsWhenTheNoteChangesAndALateDownloadDoesNotPlayOnTheNext() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"), note(2))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1)
        val gate = CompletableDeferred<Unit>().also { notes.mediaGates["voice/p/n1/voice.m4a"] = it }
        show()
        click("Open your memories"); click("Play the voice")
        click("Next memory")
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
        click("Open your memories"); click("Play the voice")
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
        click("Open your memories"); click("Play the voice")
        rule.waitUntil(5_000) { voice.plays == 1 }
        val before = voice.stops
        rule.runOnUiThread { owner.registry.currentState = Lifecycle.State.CREATED }
        rule.waitForIdle()
        assertTrue(voice.stops > before)
        rule.onNodeWithText("Play the voice").assertExists()
    }

    @Test
    fun stopWhileTheVoiceFileIsBeingWrittenNeverStartsIt() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1)
        val gate = CompletableDeferred<Unit>().also { voice.playGate = it }
        show()
        click("Open your memories"); click("Play the voice")
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount("Stop the voice") == 1 }
        click("Stop the voice")
        gate.complete(Unit)
        rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle()
        assertEquals(0, voice.plays)
        rule.onNodeWithText("Play the voice").assertExists()
    }

    private fun headings() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes().size

    @Test
    fun theOpenedScreenAndTheReaderEachHaveOneHeading() {
        show()
        assertEquals(1, headings())
        click("Open your memories")
        assertEquals(1, headings())
    }

    @Test
    fun anEmptyResultShowsTheErrorAndRetryNotDeadButtons() {
        notes.opened = emptyList()
        show()
        rule.onNodeWithText("Couldn't load the memories.").assertExists()
        rule.onNodeWithText("Try again").assertExists()
        notes.opened = listOf(note(1))
        rule.onNodeWithText("Try again").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Open your memories").assertIsEnabled()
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
        click("Open your memories"); click("Play the voice")
        rule.runOnUiThread { owner.registry.currentState = Lifecycle.State.CREATED }
        rule.waitForIdle()
        gate.complete(Unit)
        rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle()
        assertEquals(0, voice.plays)
        rule.onNodeWithText("Play the voice").assertExists()
    }

    @Test
    fun tappingPlayTwiceRunsOneDownload() {
        notes.opened = listOf(note(1, voice = "p/n1/voice.m4a"))
        notes.files["voice/p/n1/voice.m4a"] = byteArrayOf(1)
        val gate = CompletableDeferred<Unit>().also { notes.mediaGates["voice/p/n1/voice.m4a"] = it }
        show()
        click("Open your memories"); click("Play the voice")
        rule.onNodeWithText("Loading").performClick()
        gate.complete(Unit)
        rule.waitUntil(5_000) { voice.plays == 1 }
        assertEquals(1, notes.mediaCalls.size)
        assertEquals(1, voice.plays)
    }
}

private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCount(t: String) = onAllNodesWithText(t).fetchSemanticsNodes().size
private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithContentDescriptionCount(t: String) = onAllNodesWithContentDescription(t).fetchSemanticsNodes().size
