package app.jar.ui

import android.provider.Settings
import androidx.compose.animation.core.SnapSpec
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import app.jar.note.JarKind
import app.jar.ui.theme.GlassMode
import app.jar.ui.theme.JarTheme
import app.jar.ui.theme.LocalGlassMode
import app.jar.ui.theme.LocalMotion
import app.jar.ui.theme.Motion
import app.jar.ui.theme.palette
import org.junit.Assert.assertEquals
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

    @Test
    fun everyKindHasPalette() {
        val colours = JarKind.entries.map { it.palette().color }
        assertEquals(JarKind.entries.size, colours.toSet().size)
        assertEquals(Color(0xFFD9643A), JarKind.Beauty.palette().color)
        assertEquals(Color(0xFFE3A83B), JarKind.OutOfContext.palette().color)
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

    @Test
    @Config(sdk = [30])
    fun glassIsSolidBelowApi31() {
        var mode: GlassMode? = null
        rule.setContent { JarTheme { mode = LocalGlassMode.current } }
        rule.waitForIdle()
        assertEquals(GlassMode.Solid, mode)
    }

    @Test
    fun glassBlursOnApi31AndUp() {
        var mode: GlassMode? = null
        rule.setContent { JarTheme { mode = LocalGlassMode.current } }
        rule.waitForIdle()
        assertEquals(GlassMode.Blur, mode)
    }
}
