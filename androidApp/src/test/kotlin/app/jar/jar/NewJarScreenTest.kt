package app.jar.jar

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.jar.circle.Circle
import app.jar.circle.Member
import app.jar.circle.StubJars
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.ui.theme.JarTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import app.jar.seal.Openings
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NewJarScreenTest {
    @get:Rule val rule = createComposeRule()
    private val circle = Circle("c1", "Sunday Gang", "CODE", 7, LocalTime(18, 0))
    private val priya = Member("u2", "Priya", "🫙")
    private val now = Instant.fromEpochSeconds(1_800_000_000)

    private fun show(model: NewJarModel, circleName: String?, onShare: (String) -> Unit = {}, onOpen: (String) -> Unit = {}) =
        rule.setContent { JarTheme { NewJarScreen(model, circleName, "Asha", now, onShare, onOpen, {}) } }

    @Test
    fun ctaNamesFriend() {
        val existing = listOf(Jar("j0", "c1", JarKind.Beauty, Visibility.Private))
        show(NewJarModel(circle, listOf(priya), existing, StubJars(), CoroutineScope(Dispatchers.Unconfined)), "Sunday Gang")
        rule.onNodeWithText("Open your Beauty jar").assertExists()
        rule.onNodeWithText("A duo").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Make the duo with Priya").performScrollTo().performClick()
        rule.onNodeWithText("Create jar with Priya").assertExists()
    }

    @Test
    fun inviteShareSendsDuoLink() {
        var shared = ""
        var opened = ""
        show(NewJarModel(null, emptyList(), emptyList(), StubJars(), CoroutineScope(Dispatchers.Unconfined)), null, { shared = it }, { opened = it })
        rule.onNodeWithText("Create jar and send invite").performClick()
        rule.waitForIdle()
        assertTrue("app.jar://duo/ABC123" in shared, shared)
        assertTrue("from=Asha" in shared, shared)
        assertEquals("j2", opened)
    }

    @Test
    fun footerNamesTheFirstOpeningAfterStart() {
        rule.setContent {
            JarTheme { NewJarScreen(NewJarModel(circle, emptyList(), emptyList(), StubJars(), CoroutineScope(Dispatchers.Unconfined)), "Sunday Gang", "Asha", Openings.start - 1.days, {}, {}, {}) }
        }
        rule.onNodeWithText("Sealed until 30 June, 8 pm. Only you can open yours.").assertExists()
    }

    @Test
    fun pickerListsCirclesAndADuo() {
        var picked: Circle? = circle
        rule.setContent {
            JarTheme {
                NewJarScreen(
                    NewJarModel(null, emptyList(), emptyList(), StubJars(), CoroutineScope(Dispatchers.Unconfined)), null, "Asha", now, {}, {}, {},
                    circles = listOf(circle), onPickCircle = { picked = it },
                )
            }
        }
        rule.onNodeWithText("Sunday Gang").performClick()
        assertEquals(circle, picked)
        rule.onAllNodesWithText("A duo")[0].performClick()
        assertEquals(null, picked)
    }
}
