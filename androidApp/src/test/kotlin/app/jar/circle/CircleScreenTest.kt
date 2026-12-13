package app.jar.circle

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.jar.ui.theme.JarTheme
import kotlinx.datetime.LocalTime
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
            JarTheme { CircleContent(Circle("c1", "Sunday Gang", "K7M2QX", 7, LocalTime(18, 0)), CircleState(), { shared = it }, {}, {}, {}, {}) }
        }
        rule.onNodeWithText("Invite").performClick()
        assertTrue("K7M2QX" in shared, shared)
        assertTrue("app.jar://join/K7M2QX" in shared, shared)
    }
}
