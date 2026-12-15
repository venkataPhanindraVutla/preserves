package app.jar.home

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.jar.jar.HomeJar
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.seal.Openings
import app.jar.ui.theme.JarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeScreenTest {
    @get:Rule val rule = createComposeRule()
    private val now = Openings.start + 2.days + 12.hours
    private fun jar(dropped: Boolean, last: kotlin.time.Instant? = null) = HomeJar(
        "j1", "c1", "Sunday Gang", JarKind.Worries, Visibility.Circle, memberCount = 5, droppedCount = 3,
        myDropped = dropped, nextOpening = Openings.next(now), myLastNote = last,
    )

    private fun show(state: HomeState, at: kotlin.time.Instant = now, onDrop: (HomeJar) -> Unit = {}, onHaveCode: () -> Unit = {}) = rule.setContent {
        JarTheme { HomeContent(state, at, "Venkat", {}, {}, {}, onDrop, {}, {}, {}, onHaveCode) }
    }

    @Test
    fun showsFirstWaitingJar() {
        show(HomeState(listOf(jar(false)), loading = false))
        rule.onNodeWithText("THIS WEEK · 1 JAR WAITING").assertExists()
        rule.onNodeWithText("WORRIES · SUNDAY GANG").assertExists()
        rule.onNodeWithText("What's weighing on you?").assertExists()
        rule.onNodeWithText("3 of 5 dropped").assertExists()
        rule.onNodeWithText("Waiting for your note").assertExists()
        rule.onNodeWithContentDescription("Jar 1 of 1").assertExists()
    }

    @Test
    fun dropAlwaysOpensTheSheetAndShowsLastNote() {
        var dropped: HomeJar? = null
        show(HomeState(listOf(jar(true, now - 30.hours)), loading = false), onDrop = { dropped = it })
        rule.onNodeWithText("NOTHING WAITING").assertExists()
        rule.onNodeWithText("Your last note: yesterday").assertExists()
        rule.onNodeWithText("Drop a note").performScrollTo().performClick()
        assertEquals("j1", dropped?.id)
    }

    @Test
    fun emptyStateOffersFirstJarAndCode() {
        var asked = false
        show(HomeState(loading = false), onHaveCode = { asked = true })
        rule.onNodeWithText("Make your first jar").assertExists()
        rule.onNodeWithText("Have an invite code?").performClick()
        assertEquals(true, asked)
    }

    @Test
    fun beforeStartTheButtonCountsDown() {
        show(HomeState(listOf(jar(false)), loading = false), at = Openings.start - 3.days - 1.hours)
        rule.onNodeWithText("Opens for notes in 3 days").assertIsNotEnabled()
    }
}
