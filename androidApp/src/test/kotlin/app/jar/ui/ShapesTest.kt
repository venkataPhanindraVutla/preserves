package app.jar.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import app.jar.account.FirstRunContent
import app.jar.account.KeyValueStore
import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.account.Profile
import app.jar.account.ProfileContent
import app.jar.account.ProfileState
import app.jar.account.SignInContent
import app.jar.account.SignInState
import app.jar.circle.Circle
import app.jar.circle.CircleContent
import app.jar.circle.CircleState
import app.jar.circle.CirclesState
import app.jar.circle.HomeCache
import app.jar.circle.JoinCircleContent
import app.jar.circle.Member
import app.jar.circle.StubCircles
import app.jar.circle.StubJars
import app.jar.home.HomeContent
import app.jar.home.HomeState
import app.jar.jar.HomeJar
import app.jar.jar.Invite
import app.jar.jar.Jar
import app.jar.jar.JarContent
import app.jar.jar.JarState
import app.jar.jar.JarSummary
import app.jar.jar.JoinDuoContent
import app.jar.jar.NewJarModel
import app.jar.jar.NewJarScreen
import app.jar.jar.OpenedScreen
import app.jar.note.DraftStore
import app.jar.note.DropNoteModel
import app.jar.note.DropNoteSheet
import app.jar.note.EditableNote
import app.jar.note.DropResult
import app.jar.note.JarKind
import app.jar.note.NoVoicePlayer
import app.jar.note.NoteDraft
import app.jar.note.NoteMedia
import app.jar.note.NoteRepository
import app.jar.note.OpenedNote
import app.jar.note.Visibility
import app.jar.seal.Openings
import app.jar.ui.components.PrimaryButton
import app.jar.ui.theme.DarkColors
import app.jar.ui.theme.JarTheme
import app.jar.ui.theme.LightColors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The coloured shapes stay out from under words, whatever the text size and wherever the page is scrolled. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class ShapesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val now = Openings.start + 1.hours

    private object NoDrafts : DraftStore {
        override suspend fun save(d: NoteDraft) {}
        override suspend fun all() = emptyList<NoteDraft>()
        override suspend fun remove(id: String) {}
        override suspend fun readFile(name: String) = ByteArray(0)
        override suspend fun saveDelete(d: app.jar.note.NoteDelete) {}
        override suspend fun deletes() = emptyList<app.jar.note.NoteDelete>()
        override suspend fun removeDelete(id: String) {}
        override suspend fun clear() {}
    }

    private fun Color.near(o: Color) = abs(red - o.red) < 0.02f && abs(green - o.green) < 0.02f && abs(blue - o.blue) < 0.02f

    /** The lines of text with a shape's own colour among their pixels. */
    private fun overShapes(shapes: List<Color>): List<String> {
        val pixels = rule.onRoot().captureToImage().toPixelMap()
        val texts = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
        return texts.flatMap { node ->
            val result = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.singleOrNull() ?: return@flatMap emptyList()
            // An avatar is a picture with colours of its own.
            if (result.layoutInput.text.length == 1 || result.layoutInput.text.none { it.isLetterOrDigit() }) return@flatMap emptyList()
            (0 until result.lineCount).mapNotNull { i ->
                val line = Rect(result.getLineLeft(i), result.getLineTop(i), result.getLineRight(i), result.getLineBottom(i)).translate(node.positionInRoot).intersect(node.boundsInRoot)
                val hit = !line.isEmpty && (line.left.roundToInt().coerceAtLeast(0) until line.right.roundToInt().coerceAtMost(pixels.width)).any { x ->
                    (line.top.roundToInt().coerceAtLeast(0) until line.bottom.roundToInt().coerceAtMost(pixels.height)).any { y -> shapes.any { pixels[x, y].near(it) } }
                }
                if (hit) result.layoutInput.text.text.take(30) + " line $i" else null
            }
        }
    }

    private fun check(before: () -> Unit = {}, content: @Composable () -> Unit) {
        var scale by mutableStateOf(1f)
        var dark by mutableStateOf(false)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) { JarTheme(dark = dark) { key(scale, dark) { content() } } }
        }
        val bad = mutableListOf<String>()
        for (d in listOf(false, true)) for (s in listOf(1f, 1.5f, 2f)) {
            scale = s; dark = d; rule.waitForIdle(); before(); rule.waitForIdle()
            // In the dark theme words may be teal or terracotta themselves.
            val shapes = if (d) listOf(DarkColors.mustard) else LightColors.run { listOf(mustard, teal, terracotta) }
            for (step in 0..3) {
                overShapes(shapes).forEach { bad += "${if (d) "dark" else "light"} ${s}x scroll $step: $it" }
                val pages = rule.onAllNodes(hasScrollAction())
                if (pages.fetchSemanticsNodes().isEmpty()) break
                pages.onFirst().performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.5f, durationMillis = 400) }; rule.waitForIdle()
            }
        }
        assertEquals(emptyList(), bad)
    }

    @Test fun signIn() = check { SignInContent(SignInState.EnterEmail(), 0, {}, {}, {}, {}, {}) }
    @Test fun signInWithTheEmailField() = check { SignInContent(SignInState.EnterEmail(Notice(Msg.NO_SIGNAL)), 0, {}, {}, {}, {}, {}) }
    @Test fun emailCode() = check { SignInContent(SignInState.CodeSent("someone.with.a.long.name@example.com", 45_000), 0, {}, {}, {}, {}, {}) }
    @Test fun nameEntry() = check { FirstRunContent(ProfileState()) { _, _ -> } }
    @Test fun profile() = check { ProfileContent(ProfileState(Profile("u1", "Asha")), { _, _ -> }, {}, {}, {}) }
    @Test fun joinGroup() = check { JoinCircleContent(Invite.Circle("AB12CD", "Priya", "The very long weekend gang"), CirclesState(), now, {}, {}) }
    /** On one line in the middle, at the largest text too. */
    private fun inviteLabel(content: @Composable () -> Unit) {
        rule.setContent { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) { JarTheme(content = content) } }
        val node = rule.onNodeWithText("AN INVITE").fetchSemanticsNode()
        val text = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
        assertEquals(1, text.lineCount)
        assertEquals(rule.onRoot().fetchSemanticsNode().size.width / 2f, node.boundsInRoot.center.x, 2f)
    }
    @Test fun groupInviteLabel() = inviteLabel { JoinCircleContent(Invite.Circle("AB12CD", "Priya", "Sunday Gang"), CirclesState(), now, {}, {}) }
    @Test fun duoInviteLabel() = inviteLabel { JoinDuoContent(Invite.Duo("AB12CD", "Priya", JarKind.Letters), CirclesState(), now, {}, {}) }

    @Test fun joinDuo() = check { JoinDuoContent(Invite.Duo("AB12CD", "Priya", JarKind.Letters), CirclesState(), now, {}, {}) }
    @Test fun noteSheet() = check { DropNoteSheet(DropNoteModel(Jar("j1", null, JarKind.Letters, Visibility.Private), NoDrafts, {}, Clock.System, "u1"), NoteMedia.None, now, onClose = {}) }
    @Test fun songSheet() = check { DropNoteSheet(DropNoteModel(Jar("j1", null, JarKind.Songs, Visibility.Private), NoDrafts, {}, Clock.System, "u1"), NoteMedia.None, now, onClose = {}) }
    @Test fun jar() = check {
        JarContent(JarState(Jar("j1", null, JarKind.Letters, Visibility.Private, name = "The very long weekend in Goa with us all"), summary = JarSummary(3, 3, 1, false, now), now = now, error = Notice(Msg.NO_SIGNAL),
            editable = listOf(EditableNote("n1", "j1", now)), refused = listOf(NoteDraft("d1", "j1", JarKind.Letters, now, "x", failed = DropResult.NotMember))), "u1", "Asha", {}, {}, {}, {}, {}, {})
    }

    private val longName = "The very long weekend in Goa with us all"
    private val gang = Circle("c1", longName, "AB12CD", 7, LocalTime(18, 0), "u2")
    @Test fun group() = check {
        CircleContent(gang, CircleState(listOf(Member("u1", "Asha", ""), Member("u2", "Venkataphanindra", "")), loaded = true), HomeState(loading = false), "u1", "Asha", now, Notice(Msg.GROUP_HAS_NOTES), false, false, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {})
    }
    /** The little jar of a row, the only picture on these screens, drawn for the notes in it and not for who took part this week. */
    private fun littleJar(content: @Composable (HomeJar) -> Unit) {
        val row = HomeJar("g1", "c1", "Gang", JarKind.Beauty, Visibility.Circle, memberCount = 2, droppedCount = 0, myDropped = false, nextOpening = Openings.next(now), sealedCount = 5)
        var jar by mutableStateOf(row)
        rule.setContent { JarTheme { key(jar) { content(jar) } } }
        fun drawn(j: HomeJar): List<Int> {
            jar = j; rule.waitForIdle()
            return rule.onNode(hasContentDescriptionExactly(""), useUnmergedTree = true).captureToImage().asAndroidBitmap().let { b -> IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }.toList() }
        }
        val five = drawn(row)
        assertEquals(five, drawn(row.copy(droppedCount = 2)), "the same notes, more people this week")
        assertNotEquals(five, drawn(row.copy(sealedCount = 6)), "one more note")
    }
    @Test fun littleJarOnHome() = littleJar { HomeContent(HomeState(listOf(it), loading = false), now, "Asha", {}, {}, {}, {}, {}, {}, {}, {}) }
    @Test fun littleJarInAGroup() = littleJar { CircleContent(gang, CircleState(loaded = true), HomeState(listOf(it), loading = false), "u1", "Asha", now, null, false, false, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}) }

    @Test fun home() = check {
        val jars = JarKind.entries.mapIndexed { i, k -> HomeJar("h$i", "c1", longName, k, Visibility.Circle, name = longName, memberCount = 5, droppedCount = 0, myDropped = i > 3, nextOpening = Openings.next(now)) }
        HomeContent(HomeState(jars, loading = false), now, "Asha", {}, {}, {}, {}, {}, {}, {}, {}, said = Notice(Msg.NOT_IN_GROUP, "The very long weekend gang"),
            refused = listOf(NoteDraft("d1", "gone", JarKind.Letters, now, "Some words of mine that go on", failed = DropResult.NotMember, jarName = "The very long weekend in Goa with us all")))
    }
    @Test fun newJar() = check {
        val store = object : KeyValueStore {
            override fun get(key: String): String? = null
            override fun put(key: String, value: String) {}
            override fun remove(key: String) {}
        }
        val model = remember { NewJarModel(gang, listOf(gang), "u1", StubJars(), StubCircles(), HomeCache(store, "u1"), CoroutineScope(Dispatchers.Unconfined)) }
        NewJarScreen(model, now, {}, {}, {})
    }

    private val opened = now + 1.hours
    private val openedJar = HomeJar("j1", "c1", "Sunday Gang", JarKind.Worries, Visibility.Circle, name = "Our first year of small worries", memberCount = 5, droppedCount = 5, myDropped = true, nextOpening = opened, openedAt = opened, openedCount = 3)
    private object Notes : NoteRepository {
        override suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray) {}
        override suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?) = error("unused")
        override suspend fun editable(jarId: String) = emptyList<EditableNote>()
        override suspend fun update(n: EditableNote) = true
        override suspend fun delete(n: EditableNote) {}
        override suspend fun removeMedia(bucket: String, path: String) {}
        override suspend fun opened(jarId: String, openedAt: kotlin.time.Instant) =
            listOf("Asha", "Priya", "Rohan").mapIndexed { i, n -> OpenedNote("n$i", "u${i + 1}", openedAt, "I keep thinking about the exam.", null, null, null, null, n) }
        override suspend fun media(bucket: String, path: String) = ByteArray(0)
        override fun userId() = "u1"
    }
    @Composable private fun Opened() = OpenedScreen(openedJar, "u1", opened + 1.hours, Notes, NoVoicePlayer, {}, {})
    @Test fun openedJar() = check { Opened() }
    @Test fun openedNote() = check(before = { rule.onNodeWithText("Start reading").performClick() }) { Opened() }

    /** WCAG contrast of the darkest against the lightest thing in the button's middle. */
    @Test
    fun aDisabledButtonIsOpaqueWithReadableWords() {
        var dark by mutableStateOf(false)
        rule.setContent { JarTheme(dark = dark) { Box(Modifier.background(Color.Red)) { PrimaryButton("Start my jar", {}, enabled = false) } } }
        for (d in listOf(false, true)) {
            dark = d; rule.waitForIdle()
            val p = rule.onNodeWithText("Start my jar").captureToImage().toPixelMap()
            val fill = p[p.width / 4, p.height / 2]
            val lum = (p.width / 4 until p.width * 3 / 4).flatMap { x -> (p.height / 4 until p.height * 3 / 4).map { p[x, it].luminance() } }
            val ratio = (lum.max() + 0.05f) / (lum.min() + 0.05f)
            assertTrue(ratio >= 4.5f, "dark=$d: $ratio")
            assertTrue(abs(fill.red - fill.blue) < 0.15f, "dark=$d: the red behind shows through, $fill")
        }
    }
}
