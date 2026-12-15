package app.jar.circle

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.jar.seal.Openings
import app.jar.ui.theme.JarTheme
import kotlinx.datetime.LocalTime
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CircleScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun shareSendsCodeAndLink() {
        var shared = ""
        rule.setContent {
            JarTheme { CircleContent(Circle("c1", "Sunday Gang", "K7M2QX", 7, LocalTime(18, 0)), CircleState(), { shared = it }, {}, {}, {}, {}, myName = "Asha", now = Openings.start + 1.hours) }
        }
        rule.onNodeWithText("Invite").performClick()
        assertEquals("Join Sunday Gang on Preserves. Our jars open on 31 December, 8 pm. https://venkataphanindravutla.github.io/preserves/p/?c=K7M2QX&from=Asha&name=Sunday%20Gang", shared)
    }

    @Test
    fun showsTheCodeAndCopiesIt() {
        var copied = ""
        rule.setContent {
            JarTheme { CircleContent(Circle("c1", "Sunday Gang", "K7M2QX", 7, LocalTime(18, 0)), CircleState(), {}, {}, {}, {}, {}, onCopy = { copied = it }) }
        }
        rule.onNodeWithText("Code K7M2QX").assertExists()
        rule.onNodeWithText("Copy code").performClick()
        kotlin.test.assertEquals("K7M2QX", copied)
    }

    @Test
    fun changingReminderSavesAndReschedules() {
        val saved = mutableListOf<Pair<Int, LocalTime>>()
        rule.setContent {
            JarTheme {
                CircleContent(
                    Circle("c1", "Sunday Gang", "K7M2QX", 7, LocalTime(18, 0)), CircleState(), {}, {}, {}, {}, {},
                    onReminder = { d, t -> saved += d to t },
                )
            }
        }
        rule.onNodeWithText("Reminder: Sundays at 18:00").performClick()
        rule.onNodeWithText("Fridays").performScrollTo().performClick()
        rule.onNodeWithText("Later").performScrollTo().performClick()
        rule.onNodeWithText("Save reminder").performScrollTo().performClick()
        kotlin.test.assertEquals(listOf(5 to LocalTime(18, 30)), saved)
    }

    private val gang = Circle("c1", "Sunday Gang", "K7M2QX", 7, LocalTime(18, 0), "u1")
    private val state = CircleState(members = listOf(Member("u1", "Asha", "🫙"), Member("u2", "Priya", "🌻")))

    @Test
    fun makerRemovesAMateAfterConfirming() {
        val removed = mutableListOf<String>()
        rule.setContent { JarTheme { CircleContent(gang, state, {}, {}, {}, {}, {}, me = "u1", onRemove = { removed += it.userId }) } }
        rule.onNodeWithContentDescription("Remove Asha").assertDoesNotExist()
        rule.onNodeWithContentDescription("Remove Priya").performScrollTo().performClick()
        kotlin.test.assertEquals(emptyList<String>(), removed)
        rule.onNodeWithText("Remove Priya from Sunday Gang?").performScrollTo().assertExists()
        rule.onNodeWithText("Remove them").performScrollTo().performClick()
        kotlin.test.assertEquals(listOf("u2"), removed)
    }

    @Test
    fun membersCannotRemove() {
        rule.setContent { JarTheme { CircleContent(gang, state, {}, {}, {}, {}, {}, me = "u2") } }
        rule.onNodeWithContentDescription("Remove Asha").assertDoesNotExist()
        rule.onNodeWithContentDescription("Remove Priya").assertDoesNotExist()
    }
}
