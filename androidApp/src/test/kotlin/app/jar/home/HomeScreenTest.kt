package app.jar.home

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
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
    private fun jar(dropped: Boolean, last: kotlin.time.Instant? = null, id: String = "j1", kind: JarKind = JarKind.Worries) = HomeJar(
        id, "c1", "Sunday Gang", kind, Visibility.Circle, memberCount = 5, droppedCount = 3,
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

    @Test
    fun failedLoadWithNothingCachedShowsTheErrorNotEmpty() {
        show(HomeState(loading = false, error = app.jar.account.Notice(app.jar.account.Msg.SOMETHING_WRONG)))
        rule.onNodeWithText("Make your first jar").assertDoesNotExist()
        rule.onNodeWithText("Something went wrong. Try again.").assertExists()
    }

    private fun duo(members: Int) = HomeJar(
        "d1", null, null, JarKind.Letters, Visibility.Duo, code = "XY34ZW", memberCount = members, droppedCount = 0,
        myDropped = false, nextOpening = Openings.next(now),
    )

    @Test
    fun aDuoWaitingForItsFriendOffersTheInviteButAFullOneDoesNot() {
        show(HomeState(listOf(duo(1)), loading = false))
        rule.onNodeWithText("Invite again").assertExists()
    }

    @Test
    fun aFullDuoHasNoInvite() {
        show(HomeState(listOf(duo(2)), loading = false))
        rule.onNodeWithText("Invite again").assertDoesNotExist()
    }

    @Test
    fun theJarOnScreenStaysWhenARefreshReSorts() {
        val state = mutableStateOf(HomeState(listOf(jar(false, id = "a", kind = JarKind.Worries), jar(false, id = "b", kind = JarKind.Songs)), loading = false))
        rule.setContent { JarTheme { HomeContent(state.value, now, "Venkat", {}, {}, {}, {}, {}, {}, {}, {}) } }
        rule.onRoot().performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Jar 2 of 2").assertExists()
        state.value = HomeState(listOf(jar(false, id = "c", kind = JarKind.Beauty), jar(false, id = "a"), jar(false, id = "b", kind = JarKind.Songs)), loading = false)
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Jar 3 of 3").assertExists()
    }

    @Test
    fun focusJarBringsItOnScreenOnce() {
        var focused = 0
        val jars = listOf(jar(false, id = "a"), jar(false, id = "b", kind = JarKind.Songs))
        rule.setContent { JarTheme { HomeContent(HomeState(jars, loading = false), now, "Venkat", {}, {}, {}, {}, {}, {}, {}, {}, focusJar = "b", onFocused = { focused++ }) } }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Jar 2 of 2").assertExists()
        assertEquals(1, focused)
    }

    @Test
    fun nowTicksEveryMinuteAndOnResume() {
        val clock = object : kotlin.time.Clock { var t = now; override fun now() = t }
        rule.mainClock.autoAdvance = false
        rule.setContent { androidx.compose.material3.Text(rememberNow(clock).toString()) }
        rule.onNodeWithText(now.toString()).assertExists()
        clock.t = now + 5.hours
        rule.mainClock.advanceTimeBy(61_000)
        rule.onNodeWithText((now + 5.hours).toString()).assertExists()
    }
}
