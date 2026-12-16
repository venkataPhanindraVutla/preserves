package app.jar.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.jar.jar.HomeJar
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.seal.Openings
import app.jar.ui.components.skeleton
import app.jar.ui.theme.JarTheme
import kotlin.time.Duration.Companion.minutes
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeScreenTest {
    @get:Rule val rule = createComposeRule()
    private val now = Openings.start + 2.days + 12.hours
    private val taps = mutableListOf<String>()

    private fun jar(dropped: Boolean, last: kotlin.time.Instant? = null, id: String = "j1", kind: JarKind = JarKind.Worries, name: String? = null) = HomeJar(
        id, "c1", "Sunday Gang", kind, Visibility.Circle, name, memberCount = 5, droppedCount = 3,
        myDropped = dropped, nextOpening = Openings.next(now), myLastNote = last,
    )

    private fun mine(dropped: Boolean, last: kotlin.time.Instant? = null, name: String? = null) =
        jar(dropped, last, id = "me", name = name).copy(visibility = Visibility.Private, circleId = null, circleName = null, memberCount = 1, droppedCount = if (dropped) 1 else 0)

    /** A two-person jar; Priya is in it unless [members] is 1. */
    private fun duo(members: Int, id: String = "d1", name: String? = null) = HomeJar(
        id, null, null, JarKind.Letters, Visibility.Duo, name, code = "XY34ZW", memberCount = members, droppedCount = 0,
        myDropped = false, nextOpening = Openings.next(now), partnerName = if (members == 2) "Priya" else null,
    )

    private fun HomeJar.opened() = copy(openedAt = now - 1.days, openedCount = 3)
    private fun loaded(vararg jars: HomeJar) = HomeState(jars.toList(), loading = false)
    private val noSignal = HomeState(loading = false, error = app.jar.account.Notice(app.jar.account.Msg.NO_SIGNAL))

    private fun show(state: HomeState, at: kotlin.time.Instant = now, focusJar: String? = null, onFocused: () -> Unit = {}) =
        rule.setContent { Home(state, at, focusJar, onFocused) }

    /** Home with everything tapped written to [taps]. */
    @androidx.compose.runtime.Composable
    private fun Home(state: HomeState, at: kotlin.time.Instant = now, focusJar: String? = null, onFocused: () -> Unit = {}) = JarTheme {
        HomeContent(
            state, at, "Venkat", "🐼", onTab = { taps += it.name }, onOpenJar = { taps += "open $it" }, onAdd = { taps += "add" },
            onNewJar = { taps += "new" }, onHaveCode = { taps += "code" }, onRetry = { taps += "retry" }, focusJar = focusJar, onFocused = onFocused,
        )
    }

    private fun bring(text: String) { rule.onNode(hasScrollAction()).performScrollToNode(hasText(text)) }

    /** Jars stand two to a shelf, with no order that says which one is behind. */
    @Test
    @Config(qualifiers = "w393dp-h873dp")
    fun jarsStandSideBySideOnShelves() {
        show(loaded(jar(false, id = "a", name = "Goa"), jar(true, now, id = "b", name = "Little joys"), duo(2, name = "Us")))
        val (goa, joys, us) = listOf("Goa", "Little joys", "Us").map { rule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot }
        assertEquals(goa.top, joys.top); assertTrue(goa.right <= joys.left); assertTrue(us.top >= goa.bottom)
    }

    /** What is in it and with whom. Nothing about who has not added, or since when. */
    private fun jarSays(jar: HomeJar, title: String, vararg says: String) {
        show(loaded(jar))
        rule.onNodeWithText(title).let { n -> says.forEach { n.assert(hasText(it)) } }
        listOf(" of 5", "this week", "ago", "Waiting", "aiting for").forEach { rule.onNodeWithText(it, substring = true).assertDoesNotExist() }
    }

    @Test fun aGroupJarNamesItsGroupAndCounts() = jarSays(jar(false, name = "Goa").copy(sealedCount = 12), "Goa", "Sunday Gang · 12")
    @Test fun anEmptyJarSaysSo() = jarSays(jar(false, name = "Goa").copy(sealedCount = 0), "Goa", "Sunday Gang · Nothing inside yet")
    @Test fun aJarForTwoNamesTheFriend() = jarSays(duo(2, name = "Us").copy(sealedCount = 1), "Us", "With Priya · 1")
    @Test fun aJarOfMyOwnSaysSo() = jarSays(mine(true, now - 9.days, "Diary").copy(sealedCount = 4), "Diary", "Just you · 4")
    @Test fun aFriendWhoIsGoneIsNotInvitedAgain() { jarSays(duo(2, name = "Us").copy(partnerName = null, sealedCount = 2), "Us", "For two · 2"); rule.onNodeWithText("Invite your friend").assertDoesNotExist() }
    /** Started in Preserves without a name: it shows the kind it was, never nothing. */
    @Test fun aJarFromBeforeWithNoNameShowsItsOldKind() = jarSays(mine(true).copy(kind = JarKind.OutOfContext, sealedCount = 4), "Out of context", "Just you · 4")

    @Test
    fun anOpenedJarSaysItIsOpenAndHowMuchThereIsToRead() {
        show(loaded(jar(true, now - 30.hours, name = "Goa").opened()))
        rule.onNodeWithText("Goa").assert(hasText("Open now")).assert(hasText("Sunday Gang · 3")).performClick()
        rule.onNodeWithText("Your jars are open. Take your time.").assertExists()
        assertEquals(listOf("open j1"), taps)
    }

    @Test
    fun aJarNobodyJoinedSaysToInviteAndOpens() {
        show(loaded(duo(1, name = "Letters to us")))
        rule.onNodeWithText("Letters to us").assert(hasText("Invite your friend")).performClick()
        assertEquals(listOf("open d1"), taps)
    }

    @Test
    fun aJarReadsWhatIsInItToAScreenReader() {
        show(loaded(jar(false, name = "Goa trip").copy(sealedCount = 12)))
        rule.onNodeWithText("Goa trip").assert(hasContentDescription("Sunday Gang · 12 memories"))
            .assert(SemanticsMatcher("says what a tap does") { it.config[SemanticsActions.OnClick].label == "Open Goa trip" })
    }

    @Test
    fun theQuestionTheFaceAndTheTabsLeadOn() {
        show(loaded(jar(false, name = "Goa")))
        rule.onNodeWithText("What made you smile today?").performClick()
        rule.onNodeWithText("New jar").performClick()
        rule.onNodeWithContentDescription("You, Venkat. Your profile").performClick()
        rule.onNodeWithText("Opened").performClick()
        assertEquals(listOf("add", "new", "Profile", "Opened"), taps)
    }

    private fun lines(text: String): TextLayoutResult {
        val out = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(out) }
        return out.single()
    }

    private fun assertNotCut(text: String) = assertFalse(lines(text).let { it.didOverflowHeight || it.isLineEllipsized(it.lineCount - 1) }, "$text is cut" + lines(text).let { " w=${it.didOverflowWidth} h=${it.didOverflowHeight} size=${it.size} mp=${it.multiParagraph.width}x${it.multiParagraph.height} c=${it.layoutInput.constraints} lines=${it.lineCount}" })

    private val longName = "The very long weekend in Goa with us all" // 40, the most a name can be

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.5f)
    fun aFortyLetterNameIsNotCutAtLargeText() {
        assertEquals(40, longName.length)
        show(loaded(jar(false, name = longName).copy(circleName = "Sunday Gang of old school friends", sealedCount = 12), jar(false, id = "j2", name = "Goa")))
        listOf("What made you smile today?", "New jar", "Opened").forEach(::assertNotCut)
        bring(longName)
        listOf(longName, "Sunday Gang of old school friends · 12").forEach(::assertNotCut)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w393dp-h873dp-xhdpi")
    fun aFortyLetterNameIsWhole() {
        show(loaded(jar(false, name = longName), jar(false, id = "j2", name = "Goa")))
        assertNotCut(longName)
    }

    /** Home on a 360 x 640 phone at the largest text size, less 72 dp for the system bars. */
    private fun showLargest(state: HomeState) = rule.setContent {
        assertEquals(2f, LocalDensity.current.fontScale)
        Box(Modifier.padding(vertical = 36.dp)) { Home(state) }
    }

    /** All of it is on screen, none clipped away, and it is tall enough to tap. */
    private fun SemanticsNodeInteraction.assertWholeAndTappable(): SemanticsNodeInteraction {
        val whole = getUnclippedBoundsInRoot()
        val shown = fetchSemanticsNode().boundsInRoot
        assertTrue(whole.bottom - whole.top >= 48.dp, "$whole is too short")
        with(rule.density) { assertEquals((whole.bottom - whole.top).toPx(), shown.height, 1f, "$whole is cut to $shown") }
        return this
    }

    private fun tabsWork() {
        taps.clear()
        listOf("Opened", "Profile").forEach { rule.onNodeWithText(it).assertWholeAndTappable().performClick() }
        assertEquals(listOf("Opened", "Profile"), taps)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun everythingStaysReachableAtTheLargestText() {
        showLargest(loaded(jar(false, id = "a", name = "Goa trip"), jar(false, id = "b", name = "Worries")))
        tabsWork()
        rule.onNodeWithText("What made you smile today?").assertIsDisplayed()
        rule.onNodeWithText("New jar").performScrollTo().assertWholeAndTappable()
        bring("Goa trip"); rule.onNodeWithText("Goa trip").performClick()
        assertEquals("open a", taps.last())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun makeYourFirstJarStaysReachableAtTheLargestText() {
        showLargest(HomeState(loading = false))
        tabsWork(); taps.clear()
        listOf("Make your first jar", "I have an invite").forEach { bring(it); rule.onNodeWithText(it).performScrollTo().assertWholeAndTappable().performClick() }
        assertEquals(listOf("new", "code"), taps)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun aFailedLoadKeepsTheMessageAndRetryReachableAtTheLargestText() {
        showLargest(noSignal)
        tabsWork(); taps.clear()
        rule.onNodeWithText("No signal. Try again when you're back online.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Try again").performScrollTo().assertWholeAndTappable().performClick()
        assertEquals(listOf("retry"), taps)
    }

    /** What the line at the top says on [at]. */
    private fun yearLine(expected: String, vararg jars: HomeJar, at: kotlin.time.Instant = now) {
        show(loaded(*jars), at = at)
        rule.onNodeWithText(expected).assertExists()
        // Never a countdown.
        listOf("days", "31 December").forEach { rule.onNodeWithText(it, substring = true).assertDoesNotExist() }
    }

    @Test fun theLineCountsWhatIsKept() = yearLine("14 memories kept this year", jar(false).copy(sealedCount = 12), mine(true).copy(sealedCount = 2))
    @Test fun theLineCountsOne() = yearLine("1 memory kept this year", jar(false).copy(sealedCount = 1))
    @Test fun withNothingYetTheLineIsKind() = yearLine("A fresh start. Nothing to catch up on.", jar(false).copy(sealedCount = 0))

    /** A list last read before [opening]: the server said that was its jars' next opening. */
    private fun seenBefore(opening: kotlin.time.Instant) = jar(true, now).copy(nextOpening = opening, sealedCount = 3)
    @Test fun aListFromBeforeTheOpeningSaysTheJarsAreOpening() = Openings.next(now).let { yearLine("Your jars are opening", seenBefore(it), at = it + 1.minutes) }
    @Test fun aWeekAfterTheOpeningAnOldListNoLongerSaysSo() = Openings.next(now).let { yearLine("3 memories kept this year", seenBefore(it), at = it + 7.days) }

    @Test
    fun emptyStateOffersTheFirstJarAndAnInvite() {
        show(HomeState(loading = false))
        listOf("Make your first jar", "I have an invite").forEach { bring(it); rule.onNodeWithText(it).performScrollTo().performClick() }
        rule.onNodeWithText("What made you smile today?").assertDoesNotExist() // nowhere to put it yet
        rule.onNodeWithText("New jar").assertDoesNotExist()
        rule.onNodeWithContentDescription("Loading your jars").assertDoesNotExist()
        assertEquals(listOf("new", "code"), taps)
        rule.onNodeWithText("It opens on 31 December.", substring = true).assertExists()
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun emptyStateHeadingIsVisibleOnAShortScreen() {
        show(HomeState(loading = false))
        rule.onNodeWithText("Your first jar").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun loadingShowsPlaceholdersWithOneLabelAndKeepsTheTabs() {
        show(HomeState(loading = true))
        rule.onNodeWithContentDescription("Loading your jars").assertIsDisplayed()
            .assert(SemanticsMatcher("has nothing else to read inside") { it.children.isEmpty() })
        rule.onNodeWithText("Make your first jar").assertDoesNotExist()
        tabsWork()
    }

    @Test
    fun aJoinedJarOnItsWayIsOnePlaceholderBesideTheOthers() {
        show(HomeState(listOf(jar(false, name = "Goa")), loading = true))
        rule.onNodeWithText("Goa").assertExists()
        rule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Loading your jars"))
    }

    @Test
    fun offlineWithNothingCachedSaysSoOffersRetryAndKeepsTheTabs() {
        show(noSignal)
        rule.onNodeWithText("Make your first jar").assertDoesNotExist()
        rule.onNodeWithContentDescription("Loading your jars").assertDoesNotExist()
        rule.onNodeWithText("No signal. Try again when you're back online.").assertExists()
        rule.onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry"), taps)
        tabsWork()
    }

    /** The grey of one placeholder block now and half a breath (700 ms) later. */
    private fun breath(reduce: Boolean): Pair<Int, Int> {
        rule.mainClock.autoAdvance = false
        rule.setContent { JarTheme(motion = app.jar.ui.theme.Motion(reduce)) { Box(Modifier.testTag("block").background(Color.White).skeleton().size(10.dp)) } }
        rule.mainClock.advanceTimeByFrame()
        fun grey() = rule.onNodeWithTag("block").captureToImage().toPixelMap()[5, 5].toArgb()
        val first = grey()
        rule.mainClock.advanceTimeBy(700)
        return first to grey()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun placeholdersBreathe() = breath(reduce = false).let { (a, b) -> assertTrue(a != b) }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun placeholdersStayStillWhenTheSystemRemovesAnimations() = breath(reduce = true).let { (a, b) -> assertEquals(a, b) }

    @Test
    fun aRefreshThatReSortsKeepsTheScrolledRows() {
        val many = (1..12).map { jar(false, id = "j$it", name = "Jar $it") }
        val state = mutableStateOf(HomeState(many, loading = false))
        rule.setContent { Home(state.value) }
        bring("Jar 9")
        rule.onNodeWithText("Jar 9").assertIsDisplayed()
        state.value = HomeState(listOf(jar(false, id = "new", name = "Brand new")) + many, loading = false)
        rule.waitForIdle()
        rule.onNodeWithText("Jar 9").assertIsDisplayed()
    }

    @Test
    fun focusJarScrollsToItAndReportsOnce() {
        var focused = 0
        val many = (1..12).map { jar(false, id = "j$it", name = "Jar $it") }
        show(HomeState(many, loading = false), focusJar = "j11", onFocused = { focused++ })
        rule.waitForIdle()
        rule.onNodeWithText("Jar 11").assertIsDisplayed()
        assertEquals(1, focused)
    }

    @Test
    fun nowTicksEveryMinuteAndOnResume() {
        val clock = object : kotlin.time.Clock { var t = now; override fun now() = t }
        rule.mainClock.autoAdvance = false
        rule.setContent { androidx.compose.material3.Text(rememberNow(clock).toString()) }
        rule.onNodeWithText(now.toString()).assertExists()
        clock.t = now + 5.hours
        rule.mainClock.advanceTimeBy(61_000)
        rule.onNodeWithText((now + 5.hours).toString()).assertExists()
    }
}
