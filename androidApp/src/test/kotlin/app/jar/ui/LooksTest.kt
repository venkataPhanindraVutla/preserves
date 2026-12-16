package app.jar.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.jar.circle.Circle
import app.jar.circle.CirclesState
import app.jar.circle.JoinCircleContent
import app.jar.jar.Invite
import app.jar.jar.JarLook
import app.jar.jar.JarPicture
import app.jar.jar.JoinDuoContent
import app.jar.seal.Openings
import app.jar.ui.components.AvatarPicker
import app.jar.ui.components.Avatars
import app.jar.ui.components.Face
import app.jar.ui.components.PrimaryButton
import app.jar.ui.theme.JarTheme
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class LooksTest {
    @get:Rule val rule = createComposeRule()
    private val now = Openings.start + 1.hours

    /** On one line in the middle, at the largest text too. */
    private fun inviteLabel(content: @Composable () -> Unit) {
        rule.setContent { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) { JarTheme(content = content) } }
        val node = rule.onNodeWithText("An invite", ignoreCase = true).fetchSemanticsNode()
        val text = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
        assertEquals(1, text.lineCount)
        assertEquals(rule.onRoot().fetchSemanticsNode().size.width / 2f, node.boundsInRoot.center.x, 2f)
    }
    @Test fun groupInviteLabel() = inviteLabel { JoinCircleContent(Invite.Circle("AB12CD", "Priya", "Sunday Gang"), CirclesState(), now, {}, {}) }
    @Test fun duoInviteLabel() = inviteLabel { JoinDuoContent(Invite.Duo("AB12CD", "Priya"), CirclesState(), now, {}, {}) }

    private fun pixels(description: String) = rule.onNode(hasContentDescriptionExactly(description), useUnmergedTree = true).captureToImage().asAndroidBitmap()
        .let { b -> IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }.toList() }

    @Test
    fun aJarFillsAsMoreGoesIn() {
        var n by mutableStateOf(0)
        rule.setContent { JarTheme { key(n) { JarPicture(n, JarLook(), "a jar", Modifier.size(200.dp, 260.dp)) } } }
        assertEquals(6, listOf(0, 3, 8, 15, 25, 26).map { n = it; rule.waitForIdle(); pixels("a jar") }.toSet().size)
    }

    /** Preserves 1.2.0 let people be any of its own emoji: those still show, and someone with none is their first letter. */
    @Test
    fun aFaceThatIsNotOneOfTheTwentyShowsItself() {
        rule.setContent { JarTheme { Column { listOf("🫙", "", "🐼").forEach { Box(Modifier.testTag("face$it")) { Face(it, "Venkat") } } } } }
        fun drawn(tag: String) = rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap().let { b -> IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }.toList() }
        assertEquals(3, listOf("face🫙", "face", "face🐼").map(::drawn).toSet().size)
    }

    @Test
    fun everyCharacterHasItsOwnPictureAndName() {
        rule.setContent { JarTheme { AvatarPicker(Avatars.first(), {}) } }
        val names = listOf("Panda", "Sunflower", "Bear", "Bunny", "Fox", "Frog", "Duck", "Penguin", "Hedgehog", "Cat", "Elephant", "Squirrel", "Whale", "Mushroom", "Snail", "Teddy", "Lamb", "Strawberry", "Cloud", "Little bird")
        names.forEach { rule.onNodeWithContentDescription(it).assertExists() }
        assertEquals(20, names.map(::pixels).toSet().size)
    }

    /** WCAG contrast of the darkest against the lightest thing in the button's middle. */
    @Test
    fun aDisabledButtonIsOpaqueWithReadableWords() {
        var dark by mutableStateOf(false)
        rule.setContent { JarTheme(dark = dark) { Box(Modifier.background(Color.Green)) { PrimaryButton("Start my jar", {}, enabled = false) } } }
        for (d in listOf(false, true)) {
            dark = d; rule.waitForIdle()
            val p = rule.onNodeWithText("Start my jar").captureToImage().toPixelMap()
            val fill = p[p.width / 4, p.height / 2]
            val lum = (p.width / 4 until p.width * 3 / 4).flatMap { x -> (p.height / 4 until p.height * 3 / 4).map { p[x, it].luminance() } }
            val ratio = (lum.max() + 0.05f) / (lum.min() + 0.05f)
            assertTrue(ratio >= 4.5f, "dark=$d: $ratio")
            assertTrue(fill.green < fill.red + 0.05f, "dark=$d: the green behind shows through, $fill")
        }
    }
}
