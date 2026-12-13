package app.jar.ui

import androidx.compose.ui.test.junit4.createComposeRule
import app.jar.account.Msg
import app.jar.account.Notice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CopyTest {
    @get:Rule val rule = createComposeRule()

    /** The strings resource must say what Msg.en says, so shared tests and the screens agree. */
    @Test
    fun everyMessageMatchesItsEnglishSource() {
        val shown = mutableMapOf<Msg, String>()
        rule.setContent { Msg.entries.forEach { shown[it] = Notice(it).text() } }
        rule.waitForIdle()
        assertEquals(Msg.entries.associateWith { it.en }, shown)
    }
}
