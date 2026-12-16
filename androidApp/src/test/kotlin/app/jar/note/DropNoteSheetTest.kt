package app.jar.note

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.jar.jar.Jar
import app.jar.seal.Openings
import app.jar.ui.theme.JarTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.test.assertEquals

private class MemDrafts : DraftStore {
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
class DropNoteSheetTest {
    @get:Rule val rule = createComposeRule()
    private val now = Openings.start + 1.hours
    private val media = NoteMedia(
        photo = { _, _, _ -> Text("PHOTO PICKER") },
        voice = { _, _, _ -> Text("VOICE RECORDER") },
        place = { _, _, _, _ -> Text("PLACE PICKER") },
    )

    private fun model(kind: JarKind, vis: Visibility = Visibility.Private) =
        DropNoteModel(Jar("j1", "c1", kind, vis), MemDrafts(), {}, Clock.System, "u1")

    private fun show(editor: NoteEditor, offline: Boolean = false, editing: Boolean = false) {
        rule.setContent { JarTheme { DropNoteSheet(editor, media, now, offline, editing, {}) } }
    }

    @Test
    fun onlyAllowedAttachmentsShown() {
        show(model(JarKind.Lessons))
        listOf("PHOTO PICKER", "PLACE PICKER", "Paste a link").forEach { rule.onNodeWithText(it).assertDoesNotExist() }
    }

    @Test
    fun everyKindOffersVoice() {
        var current by mutableStateOf<NoteEditor>(model(JarKind.entries.first()))
        rule.setContent { JarTheme { DropNoteSheet(current, media, now, onClose = {}) } }
        for (kind in JarKind.entries) {
            current = model(kind)
            rule.waitForIdle()
            rule.onNodeWithText("VOICE RECORDER").assertExists()
        }
    }

    @Test
    fun songsShowsALinkField() {
        show(model(JarKind.Songs))
        rule.onNodeWithText("Paste a link", ignoreCase = true).assertExists()
        rule.onNodeWithText("PHOTO PICKER").assertDoesNotExist()
    }

    @Test
    fun placesShowsAPlacePickerAndPhoto() {
        show(model(JarKind.Places))
        rule.onNodeWithText("PLACE PICKER").assertExists()
        rule.onNodeWithText("PHOTO PICKER").assertExists()
        rule.onNodeWithText("VOICE RECORDER").assertExists()
    }

    @Test
    fun beautyShowsPhotoAndVoice() {
        show(model(JarKind.Beauty))
        rule.onNodeWithText("PHOTO PICKER").assertExists()
        rule.onNodeWithText("VOICE RECORDER").assertExists()
    }

    @Test
    fun problemMessageShown() {
        val msg = mapOf(
            DraftProblem.Empty to "Write something, or add a photo, before you drop it.",
            DraftProblem.TooLong to "That's too long for this jar.",
            DraftProblem.BadLink to "That link needs to start with http:// or https://.",
            DraftProblem.NeedsPlace to "Pin a spot on the map and give it a name.",
            DraftProblem.NotAllowed to "This jar doesn't take that kind of attachment.",
        )
        assertEquals(DraftProblem.entries.toSet(), msg.keys)
        var current by mutableStateOf<NoteEditor>(model(JarKind.Lessons))
        rule.setContent { JarTheme { DropNoteSheet(current, media, now, onClose = {}) } }
        for ((problem, text) in msg) {
            val m = when (problem) {
                DraftProblem.Empty -> model(JarKind.Lessons)
                DraftProblem.TooLong -> model(JarKind.Lessons).also { it.setBody("x".repeat(2001)) }
                DraftProblem.BadLink -> model(JarKind.Songs).also { it.setLink("ftp://x") }
                DraftProblem.NeedsPlace -> model(JarKind.Places).also { it.setBody("hi") }
                DraftProblem.NotAllowed -> model(JarKind.Lessons).also { it.setLink("https://x.com") }
            }
            runBlocking { m.submit() }
            assertEquals(problem, m.state.value.problem)
            current = m
            rule.waitForIdle()
            rule.onNodeWithText(text).assertExists()
        }
    }

    @Test
    fun sharedJarShowsSignedLine() {
        show(model(JarKind.Beauty, Visibility.Circle))
        rule.onNodeWithText("Signed with your name").assertExists()
    }

    @Test
    fun privateJarHasNoSignedLine() {
        show(model(JarKind.Beauty, Visibility.Private))
        rule.onNodeWithText("Signed with your name").assertDoesNotExist()
    }

    @Test
    fun offlineEditSaysConnect() {
        show(model(JarKind.Beauty).also { it.setBody("hi") }, offline = true, editing = true)
        rule.onNodeWithText("Connect to edit").assertExists()
        rule.onNodeWithText("Save changes").assertIsNotEnabled()
    }

    @Test
    fun sealLineNamesTheOpening() {
        show(model(JarKind.Beauty))
        rule.onNodeWithText("You can change it for 24 hours. Then it's sealed until 31 December, 8 pm, even from you.").assertExists()
    }
}
