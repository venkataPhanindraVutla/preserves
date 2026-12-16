package app.jar.ui

import android.provider.Settings
import androidx.compose.animation.core.SnapSpec
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import app.jar.ui.theme.DarkColors
import app.jar.ui.theme.JarTheme
import app.jar.ui.theme.LightColors
import app.jar.ui.theme.LocalMotion
import app.jar.ui.theme.Motion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeTest {
    @get:Rule val rule = createComposeRule()

    /** Everything words are drawn in, on everything they are drawn on, by day and in the evening. */
    @Test
    fun wordsCanBeReadOnEveryGround() {
        for (c in listOf(LightColors, DarkColors)) {
            for (text in listOf(c.ink, c.inkMuted, c.accent, c.danger)) for (ground in c.page + c.ground + c.paper) assertReadable(text, ground)
            assertReadable(c.onAccent, c.accent)
        }
        assertReadable(LightColors.ink, LightColors.gold) // a first letter or an old emoji's circle
        assertReadable(LightColors.ink, LightColors.rose) // swiped away
    }

    private fun assertReadable(text: Color, ground: Color) {
        val (a, b) = listOf(text.luminance(), ground.luminance()).sortedDescending()
        assertTrue("$text on $ground: ${(a + 0.05f) / (b + 0.05f)}", (a + 0.05f) / (b + 0.05f) >= 4.5f)
    }

    @Test
    fun reduceMotionSnaps() {
        Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        var m: Motion? = null
        rule.setContent { JarTheme { m = LocalMotion.current } }
        rule.waitForIdle()
        assertTrue(m!!.reduce)
        assertTrue(m!!.noteDrop is SnapSpec)
        assertTrue(m!!.jarFill is SnapSpec)
        assertTrue(m!!.seal is SnapSpec)
        assertTrue(m!!.unfold is SnapSpec)
    }

    @Test
    fun motionRunsWhenAnimatorsAreOn() {
        var m: Motion? = null
        rule.setContent { JarTheme { m = LocalMotion.current } }
        rule.waitForIdle()
        assertFalse(m!!.reduce)
        assertFalse(m!!.noteDrop is SnapSpec)
        assertFalse(m!!.unfold is SnapSpec)
    }
}
