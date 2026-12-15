package app.jar.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.jar.app.Release
import app.jar.ui.theme.JarTheme
import app.jar.update.UpdateState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateBannerTest {
    @get:Rule val rule = createComposeRule()
    private val r = Release("1.2.0", 10200, "https://github.com/x/preserves.apk")
    private val calls = mutableListOf<String>()

    private fun show(state: UpdateState) =
        rule.setContent { JarTheme { UpdateBanner(state, { calls += "update" }, { calls += "continue" }, { calls += "site" }) } }

    @Test
    fun readyShowsUpdate() {
        show(UpdateState.Ready(r))
        rule.onNodeWithText("Preserves 1.2.0 is ready").assertExists()
        rule.onNodeWithText("Update").performClick()
        assertEquals(listOf("update"), calls)
    }

    @Test
    fun permissionExplainsAndContinues() {
        show(UpdateState.NeedsPermission(r))
        rule.onNodeWithText("To update itself, Preserves needs your OK to install apps. Android will ask once.").assertExists()
        rule.onNodeWithText("Continue").performClick()
        assertEquals(listOf("continue"), calls)
    }

    @Test fun downloadingShowsPercent() { show(UpdateState.Downloading(r, 42)); rule.onNodeWithText("Downloading 42%").assertExists() }

    @Test
    fun failedShowsLineAndLink() {
        show(UpdateState.Failed(r))
        rule.onNodeWithText("Couldn't update. Download it from the website instead.").performClick()
        assertEquals(listOf("site"), calls)
    }

    @Test
    fun failedOffersRetry() {
        show(UpdateState.Failed(r))
        rule.onNodeWithText("Update").performClick()
        assertEquals(listOf("update"), calls)
    }

    @Test fun installingCanBeDismissed() { show(UpdateState.Installing(r)); rule.onNodeWithText("Not now").performClick(); rule.onNodeWithText("Installing…").assertDoesNotExist() }

    @Test fun idleShowsNothing() { show(UpdateState.Idle); rule.onNodeWithText("Not now").assertDoesNotExist() }

    @Test
    fun dismissHidesIt() {
        show(UpdateState.Ready(r))
        rule.onNodeWithText("Not now").performClick()
        rule.onNodeWithText("Preserves 1.2.0 is ready").assertDoesNotExist()
    }
}
