package app.jar.jar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.rememberTextMeasurer
import app.jar.note.JarKind
import app.jar.ui.label
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class JarTagFitTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun everyTagFitsInsideThePaperTag() {
        val checked = mutableListOf<String>()
        rule.setContent {
            JarTheme {
                val measurer = rememberTextMeasurer()
                val style = Jar.type.label
                val density = LocalDensity.current.density
                val tags = JarKind.entries.map { it.label() } + listOf("New jar", "2026")
                for (tag in tags) {
                    val r = fitTag(measurer, tag, style, density)
                    assertTrue(!r.hasVisualOverflow, "$tag overflows")
                    assertTrue(r.lineCount <= 2, "$tag has ${r.lineCount} lines")
                    assertTrue(r.size.width <= 36, "$tag is ${r.size.width} wide")
                    assertTrue(r.size.height <= 26, "$tag is ${r.size.height} high")
                    checked += tag
                }
            }
        }
        rule.waitForIdle()
        assertEquals(10, checked.size)
    }
}
