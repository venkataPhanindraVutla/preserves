package app.jar.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.jar.app.AppVersion
import app.jar.ui.theme.JarTheme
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
    private val text = "A newer jar is ready. Tap to get it."

    private fun show(latest: AppVersion?, opened: MutableList<String> = mutableListOf()) =
        rule.setContent { JarTheme { UpdateBanner(latest, current = 1, onOpen = { opened += it }) } }

    @Test
    fun shownWhenServerVersionHigher() {
        val opened = mutableListOf<String>()
        show(AppVersion(2, "https://x.test/jar.apk"), opened)
        rule.onNodeWithText(text).performClick()
        assertEquals(listOf("https://x.test/jar.apk"), opened)
    }

    @Test fun hiddenWhenSameVersion() { show(AppVersion(1, "https://x.test/jar.apk")); rule.onNodeWithText(text).assertDoesNotExist() }
    @Test fun hiddenWhenUrlBlank() { show(AppVersion(2, " ")); rule.onNodeWithText(text).assertDoesNotExist() }
    @Test fun hiddenWhenCheckFailed() { show(null); rule.onNodeWithText(text).assertDoesNotExist() }

    @Test
    fun dismissHidesIt() {
        show(AppVersion(2, "https://x.test/jar.apk"))
        rule.onNodeWithText("Not now").performClick()
        rule.onNodeWithText(text).assertDoesNotExist()
    }
}
