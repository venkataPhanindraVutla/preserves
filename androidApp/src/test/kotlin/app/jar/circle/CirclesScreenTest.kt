package app.jar.circle

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.jar.ui.theme.JarTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CirclesScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun joinByCodeFlow() {
        val repo = StubCircles()
        val model = CirclesModel(repo, StubJars(), CoroutineScope(Dispatchers.Unconfined))
        rule.setContent {
            JarTheme { CirclesScreen(model, emptyMap(), Instant.fromEpochSeconds(1_800_000_000), null, {}, {}, {}, {}, {}) }
        }
        rule.onNodeWithText("Join circle").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithContentDescription("Circle code").performScrollTo().performTextInput(" ab12cd ")
        rule.onNodeWithText("Join circle").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf("AB12CD"), repo.joined)
    }

    @Test
    fun circleLinkDoesNotJoinUntilTapped() {
        val repo = StubCircles()
        val model = CirclesModel(repo, StubJars(), CoroutineScope(Dispatchers.Unconfined))
        rule.setContent {
            JarTheme { CirclesScreen(model, emptyMap(), Instant.fromEpochSeconds(1_800_000_000), "AB12CD", {}, {}, {}, {}, {}) }
        }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), repo.joined)
        rule.onNodeWithText("Join circle").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf("AB12CD"), repo.joined)
    }
}
