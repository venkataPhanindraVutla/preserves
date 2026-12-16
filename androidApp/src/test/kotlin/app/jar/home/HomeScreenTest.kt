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
    private val shared = mutableListOf<String>()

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
            state, at, "Venkat", onGroups = { taps += "groups" }, onProfile = { taps += "profile" }, onOpenJar = { taps += "open $it" },
            onDrop = { taps += "note ${it.id}" }, onNewJar = { taps += "new" }, onHaveCode = { taps += "code" },
            onShare = { shared += it }, onRetry = { taps += "retry" }, focusJar = focusJar, onFocused = onFocused,
        )
    }

    private fun bring(text: String) { rule.onNode(hasScrollAction()).performScrollToNode(hasText(text)) }

    @Test
    @Config(qualifiers = "w393dp-h873dp")
    fun sectionsShowInOrderEachJarUnderItsOwn() {
        show(loaded(
            jar(false, id = "a", name = "Late night worries"), jar(true, now - 30.hours, id = "b", name = "Songs for the drive"),
            duo(1, name = "Letters to us"), jar(false, id = "c", name = "Last year").opened(),
        ))
        val order = listOf(
            "Open now", "Last year", "Waiting for your note", "Late night worries", "Added this week", "Songs for the drive", "Nobody joined yet", "Letters to us",
        )
        assertEquals(order, order.sortedBy { rule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top })
    }

    @Test
    fun aSectionWithNoJarsIsNotShown() {
        show(loaded(jar(true, now - 30.hours)))
        rule.onNodeWithText("Added this week").assertExists()
        listOf("Open now", "Waiting for your note", "Nobody joined yet").forEach { rule.onNodeWithText(it).assertDoesNotExist() }
    }

    @Test
    fun everyJarIsARowWithItsNameAndOwnAddButton() {
        show(loaded(jar(false, id = "a", name = "Late"), jar(false, id = "b", name = "Goa trip", kind = JarKind.Places)))
        rule.onNodeWithText("Late").assertExists()
        rule.onNodeWithText("Worries · Sunday Gang").assertExists()
        rule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Add a note to Goa trip"))
        rule.onNodeWithContentDescription("Add a note to Goa trip").performClick()
        rule.onNodeWithText("Goa trip").performClick()
        assertEquals(listOf("note b", "open b"), taps)
        rule.onNodeWithText("Your jars").assertExists()
    }

    @Test
    fun theOwnersTwoUnnamedJarsTellThemselvesApart() {
        show(loaded(mine(false), duo(1).copy(kind = JarKind.Worries)))
        rule.onNodeWithText("Just me").assert(hasText("Worries")).assert(hasText("Waiting for your note"))
        rule.onNodeWithText("One friend").assert(hasText("Worries")).assert(hasText("Send the invite again"))
    }

    /** The row with one jar in it, by what it says. */
    private fun rowSays(jar: HomeJar, who: String, status: String) {
        show(loaded(jar))
        rule.onNodeWithText(who).assert(hasText(status))
        rule.onNodeWithText(" of 1", substring = true).assertDoesNotExist()
    }

    @Test fun aGroupJarCountsWhoAdded() = rowSays(jar(false, name = "Goa"), "Worries · Sunday Gang", "3 of 5 added this week")
    @Test fun aGroupOfOneWaits() = rowSays(jar(false, name = "Goa").copy(memberCount = 1, droppedCount = 0), "Worries · Sunday Gang", "Waiting for your note")
    @Test fun aGroupOfOneSaysWhenIAdded() = rowSays(jar(true, now - 30.hours, name = "Goa").copy(memberCount = 1, droppedCount = 1), "Worries · Sunday Gang", "Your note: yesterday")
    @Test fun aDuoSaysTheFriendAdded() = rowSays(duo(2, name = "Goa").copy(droppedCount = 1), "Letters · with Priya", "Priya added this week")
    @Test fun aDuoWhereOnlyIAddedSaysWhen() = rowSays(duo(2, name = "Goa").copy(droppedCount = 1, myDropped = true, myLastNote = now), "Letters · with Priya", "Your note: today")
    @Test fun aDuoWhereNobodyAddedWaits() = rowSays(duo(2), "With Priya", "Waiting for your note")
    @Test fun aPersonalJarSaysWhenIAdded() = rowSays(mine(true, now - 30.hours, "Diary"), "Worries · just me", "Your note: yesterday")
    @Test fun aPersonalJarLongAgoStillSaysWhen() = rowSays(mine(false, now - 9.days, "Diary"), "Worries · just me", "Your note: 9 days ago")
    @Test fun aDuoWhoseFriendIsGoneIsNotInvitedAgain() = rowSays(duo(2, name = "Goa").copy(partnerName = null), "Letters · one friend", "Waiting for your note")

    @Test
    fun anOpenedJarOffersReadInsteadOfAnotherNote() {
        show(loaded(jar(true, now - 30.hours).opened()))
        rule.onNodeWithText("Opened · 3 notes to read").assertExists().performClick()
        rule.onNodeWithContentDescription("Add a note to Worries").assertDoesNotExist()
        rule.onNodeWithText("Read").assertContentDescriptionEquals("Read Worries").performClick()
        assertEquals(listOf("open j1", "open j1"), taps)
    }

    @Test
    fun aJarNobodyJoinedSharesItsInviteAndStillOpens() {
        show(loaded(duo(1, name = "Letters to us")))
        rule.onNodeWithText("Invite").assertContentDescriptionEquals("Invite a friend to Letters to us").performClick()
        assertTrue(shared.single().contains("?j=XY34ZW"), shared.single())
        rule.onNodeWithText("Letters to us").performClick()
        assertEquals(listOf("open d1"), taps)
    }

    @Test
    fun aRowReadsItsNameWhoAndStatusToAScreenReader() {
        show(loaded(jar(false, name = "Goa trip")))
        rule.onNodeWithText("Goa trip").assert(hasText("Worries · Sunday Gang")).assert(hasText("3 of 5 added this week"))
            .assert(SemanticsMatcher("says what a tap does") { it.config[SemanticsActions.OnClick].label == "Open the Goa trip jar" })
            .assert(SemanticsMatcher("has no description over its text") { n -> n.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }.all { it.isEmpty() } })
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
        show(loaded(jar(false, name = longName).copy(circleName = "Sunday Gang of old school friends")))
        listOf(longName, "Worries · Sunday Gang of old school friends", "3 of 5 added this week", "New jar", "Groups").forEach(::assertNotCut)
        rule.onNodeWithContentDescription("Add a note to $longName").assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w393dp-h873dp-xhdpi")
    fun drawnSizesFollowTheMockup() {
        show(loaded(jar(false, name = longName)))
        assertNotCut(longName)
        assertTrue(lines(longName).lineCount <= 2)
        rule.onNodeWithText("Groups").assertHeightIsEqualTo(48.dp)
        rule.onNodeWithText("New jar").assertHeightIsEqualTo(48.dp)
        rule.onNodeWithContentDescription("Add a note to $longName").assertHeightIsEqualTo(48.dp)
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

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun jarsAndBottomButtonsStayReachableAtTheLargestText() {
        showLargest(loaded(jar(false, id = "a", name = "Goa trip"), jar(false, id = "b", name = "Worries")))
        rule.onNodeWithText("New jar").assertWholeAndTappable().performClick()
        rule.onNodeWithText("Groups").assertWholeAndTappable().performClick()
        rule.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Add a note to Goa trip"))
        rule.onNodeWithContentDescription("Add a note to Goa trip").assertWholeAndTappable().performClick()
        rule.onNodeWithText("Goa trip").assertIsDisplayed().performClick()
        assertEquals(listOf("new", "groups", "note a", "open a"), taps)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun makeYourFirstJarStaysReachableAtTheLargestText() {
        showLargest(HomeState(loading = false))
        rule.onNodeWithText("Make your first jar").assertWholeAndTappable().performClick()
        rule.onNodeWithText("Have an invite code?").assertWholeAndTappable().performClick()
        rule.onNodeWithText("Groups").assertWholeAndTappable().performClick()
        assertEquals(listOf("new", "code", "groups"), taps)
        rule.onNodeWithText("All jars open", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Your first jar").performScrollTo().assertIsDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun aFailedLoadKeepsTheMessageRetryAndBottomButtonsReachableAtTheLargestText() {
        showLargest(noSignal)
        rule.onNodeWithText("New jar").assertWholeAndTappable()
        rule.onNodeWithText("Groups").assertWholeAndTappable()
        rule.onNodeWithText("All jars open", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("No signal. Try again when you're back online.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Try again").performScrollTo().assertWholeAndTappable().performClick()
        assertEquals(listOf("retry"), taps)
    }

    /** What the line at the top says on [at], a moment in [now]'s half-year. */
    private fun openingLine(at: kotlin.time.Instant, expected: String, vararg jars: HomeJar = arrayOf(jar(false))) {
        show(loaded(*jars), at = at)
        rule.onNodeWithText(expected).assertExists()
    }

    @Test fun theLineCountsKolkataDaysToTheOpening() = openingLine(Openings.start, "All jars open 31 December, 8 pm, in 16 days")
    @Test fun theLineSaysTomorrow() = openingLine(Openings.next(now) - 23.hours, "All jars open tomorrow, 8 pm")
    @Test fun theLineSaysToday() = openingLine(Openings.next(now) - 3.hours, "All jars open today, 8 pm")

    @Test
    fun withJarsOpenTheLineIsAboutTheNextOpening() {
        val opening = Openings.next(now)
        openingLine(opening + 1.hours, "Next opening 30 June, 8 pm, in 181 days", jar(true, now).copy(openedAt = opening, openedCount = 3))
    }

    /** A list last read before [opening]: the server said that was its jars' next opening. */
    private fun seenBefore(opening: kotlin.time.Instant) = jar(true, now).copy(nextOpening = opening)

    @Test fun aListFromBeforeTheOpeningSaysTheJarsAreOpening() = Openings.next(now).let { openingLine(it + 1.minutes, "Your jars are opening", seenBefore(it)) }
    @Test fun aWeekAfterTheOpeningAnOldListNoLongerSaysTheJarsAreOpening() =
        Openings.next(now).let { openingLine(it + 7.days, "All jars open 30 June, 8 pm, in 174 days", seenBefore(it)) }
    @Test fun aNewListWithNothingToReadIsAboutTheNextOpening() =
        Openings.next(now).let { openingLine(it + 1.hours, "Next opening 30 June, 8 pm, in 181 days", jar(true, now).copy(nextOpening = Openings.next(it))) }
    @Test fun aWeekAfterTheOpeningTheLineCountsForAllJarsAgain() =
        Openings.next(now).let { openingLine(it + 7.days, "All jars open 30 June, 8 pm, in 174 days", jar(true, now).copy(nextOpening = Openings.next(it))) }

    /** Lines of the bottom buttons' words, and whether Groups is under the one beside it. */
    private fun bottom(first: String): Pair<Int, Boolean> {
        val (a, b) = listOf(first, "Groups").map { rule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot }
        return lines("Groups").lineCount to (b.top >= a.bottom)
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers = "w393dp-h873dp")
    fun theBottomButtonsAreSideBySide() { show(loaded(jar(false))); assertEquals(1 to false, bottom("New jar")) }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(qualifiers = "w320dp-h640dp", fontScale = 2f)
    fun theBottomButtonsStackWhenGroupsWouldBreak() { show(HomeState(loading = false)); assertEquals(1 to true, bottom("Have an invite code?")) }

    @Test
    fun emptyStateOffersFirstJarCodeAndGroups() {
        show(HomeState(loading = false))
        rule.onNodeWithText("Make your first jar").performClick()
        rule.onNodeWithText("Have an invite code?").performClick()
        rule.onNodeWithText("Groups").performClick()
        rule.onNodeWithText("New jar").assertDoesNotExist()
        rule.onNodeWithContentDescription("Loading your jars").assertDoesNotExist()
        assertEquals(listOf("new", "code", "groups"), taps)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun emptyStateHeadingIsVisibleOnAShortScreen() {
        show(HomeState(loading = false))
        rule.onNodeWithText("Your first jar").assertIsDisplayed()
    }

    private fun bottomButtonsWork() {
        rule.onNodeWithText("New jar").performClick()
        rule.onNodeWithText("Groups").performClick()
        assertEquals(listOf("new", "groups"), taps)
    }

    @Test
    fun loadingShowsPlaceholdersWithOneLabelAndKeepsTheButtons() {
        show(HomeState(loading = true))
        rule.onNodeWithContentDescription("Loading your jars").assertIsDisplayed()
            .assert(SemanticsMatcher("has nothing else to read inside") { it.children.isEmpty() })
        rule.onNodeWithText("Make your first jar").assertDoesNotExist()
        rule.onNodeWithText("All jars open", substring = true).assertExists()
        bottomButtonsWork()
    }

    @Test
    fun aJoinedJarOnItsWayIsOnePlaceholderBesideTheOthers() {
        show(HomeState(listOf(jar(false, name = "Goa")), loading = true))
        rule.onNodeWithContentDescription("Loading your jars").assertIsDisplayed().assertHeightIsEqualTo(80.dp)
        rule.onNodeWithText("Goa").assertIsDisplayed()
    }

    @Test
    fun offlineWithNothingCachedSaysSoOffersRetryAndKeepsTheButtons() {
        show(noSignal)
        rule.onNodeWithText("Make your first jar").assertDoesNotExist()
        rule.onNodeWithContentDescription("Loading your jars").assertDoesNotExist()
        rule.onNodeWithText("No signal. Try again when you're back online.").assertExists()
        rule.onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry"), taps)
        taps.clear()
        bottomButtonsWork()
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
    fun focusJarPutsThatJarFirstNotTheOneBeforeIt() {
        // In the second section, so its heading counts too.
        val many = (1..12).map { jar(it > 3, now, id = "j$it", name = "Jar $it") }
        show(HomeState(many, loading = false), focusJar = "j5")
        rule.waitForIdle()
        rule.onNodeWithText("Jar 5").assertIsDisplayed()
        rule.onNodeWithText("Jar 4").assertIsNotDisplayed()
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
