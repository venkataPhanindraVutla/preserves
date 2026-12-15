package app.jar.jar

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.jar.circle.Member
import app.jar.note.EditableNote
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.seal.Openings
import app.jar.ui.theme.JarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JarScreenTest {
    @get:Rule val rule = createComposeRule()
    private val now = Openings.start + 1.hours
    private val private = Jar("j1", "c1", JarKind.Beauty, Visibility.Private)
    private val summary = JarSummary(12, 40, 9, false, Openings.next(now))

    private fun show(state: JarState, jar: Jar = state.jar) {
        rule.setContent { JarTheme { JarContent(state.copy(jar = jar), "u1", "Asha", {}, {}, {}, {}, {}, {}) } }
    }

    @Test
    fun noContentOfSealedNotesShown() {
        val mine = EditableNote("n1", "j1", now - 2.hours, body = "dear diary, my secret")
        show(JarState(private, summary = summary, now = now, editable = listOf(mine)))
        rule.onNodeWithText("12 notes · 9 weeks").assertExists()
        rule.onNodeWithText("dear diary", substring = true).assertDoesNotExist()
    }

    @Test
    fun dropDisabledBeforeStart() {
        show(JarState(private, summary = summary, now = Openings.start - 1.hours, notStarted = true, countdown = 1.hours))
        rule.onNodeWithText("Drop this week's note").assertIsNotEnabled()
        rule.onNodeWithText("Preserves opens for notes in 1 h").assertExists()
    }

    @Test
    fun pendingChipShowsCount() {
        show(JarState(private, summary = summary, now = now, pendingDrafts = 2))
        rule.onNodeWithText("2 waiting to upload").assertExists()
    }

    @Test
    fun editableNoteShowsTimeLeft() {
        show(JarState(private, summary = summary, now = now, editable = listOf(EditableNote("n1", "j1", now - 21.hours))))
        rule.onNodeWithText("Sealing in 3 h").assertExists()
    }

    @Test
    fun sharedJarSaysWhoReads() {
        val duo = Jar("j2", null, JarKind.Beauty, Visibility.Duo, code = "ABC123")
        val readers = listOf(Member("u1", "Asha", "🦊"), Member("u2", "Priya", "🌻"))
        show(JarState(duo, readers = readers, summary = summary, now = now))
        rule.onNodeWithText("You and Priya read it on 30 June").assertExists()
        rule.onNodeWithText("ABC123").assertDoesNotExist()
    }

    @Test
    fun levelFollowsTotalForSharedAndMineForPrivate() {
        assertEquals(12 / 27f, jarLevel(private, summary))
        assertEquals(13 / 27f, jarLevel(private.copy(visibility = Visibility.Circle), summary.copy(totalNotes = 13)))
        assertEquals(1f, jarLevel(private.copy(visibility = Visibility.Duo), summary))
    }

    @Test
    fun kindPromptsMatchSpec() {
        val spec = mapOf(
            JarKind.Beauty to "Something beautiful that happened", JarKind.Worries to "What's weighing on you?",
            JarKind.Firsts to "A first time this week", JarKind.Lessons to "One thing you learned",
            JarKind.Letters to "Write to yourself in six months", JarKind.Songs to "The song of your week",
            JarKind.Places to "Where were you?", JarKind.OutOfContext to "Something someone said, out of context",
        )
        var kind by mutableStateOf(JarKind.Beauty)
        rule.setContent { JarTheme { JarContent(JarState(private.copy(kind = kind), now = now), "u1", "Asha", {}, {}, {}, {}, {}, {}) } }
        spec.forEach { (k, text) ->
            kind = k
            rule.waitForIdle()
            rule.onNodeWithText(text).assertExists()
        }
    }

    @Test
    fun duoWithOneMemberShowsInvite() {
        val duo = Jar("j2", null, JarKind.Beauty, Visibility.Duo, code = "ABC123")
        var shared = ""
        rule.setContent { JarTheme { JarContent(JarState(duo, readers = listOf(Member("u1", "Asha", "🦊")), summary = summary, now = now), "u1", "Asha", {}, {}, {}, {}, {}, { shared = it }) } }
        rule.onNodeWithText("Code ABC123").assertExists()
        rule.onNodeWithText("Share invite").performScrollTo().performClick()
        assertTrue("ABC123" in shared && "app.jar://duo/ABC123?from=Asha&kind=beauty" in shared, shared)
    }
}
