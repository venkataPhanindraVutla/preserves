package app.jar.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.account.Notice
import app.jar.jar.HomeJar
import app.jar.jar.JarLook
import app.jar.jar.JarPicture
import app.jar.jar.RefusedOnHome
import app.jar.jar.isOpened
import app.jar.jar.jarLook
import app.jar.jar.memoriesInside
import app.jar.note.NoteDraft
import app.jar.seal.Openings
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.ActionChip
import app.jar.ui.components.Backdrop
import app.jar.ui.components.BottomBar
import app.jar.ui.components.Face
import app.jar.ui.components.GroupLabel
import app.jar.ui.components.ICON_PLUS
import app.jar.ui.components.PathIcon
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.Said
import app.jar.ui.components.Shelf
import app.jar.ui.components.Tab
import app.jar.ui.components.TextAction
import app.jar.ui.components.loading
import app.jar.ui.components.skeleton
import app.jar.ui.memoryCount
import app.jar.ui.openingDay
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.RowShape
import app.jar.ui.theme.paperCard
import app.jar.ui.title
import app.jar.ui.who
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.home_empty_accent
import jar.shared.generated.resources.home_empty_body
import jar.shared.generated.resources.home_empty_prefix
import jar.shared.generated.resources.home_fresh
import jar.shared.generated.resources.home_have_code
import jar.shared.generated.resources.home_invite_friend
import jar.shared.generated.resources.home_jars
import jar.shared.generated.resources.home_kept
import jar.shared.generated.resources.home_kept_one
import jar.shared.generated.resources.home_loading
import jar.shared.generated.resources.home_make_first
import jar.shared.generated.resources.home_new_jar
import jar.shared.generated.resources.home_open_jar
import jar.shared.generated.resources.home_open_now
import jar.shared.generated.resources.home_opening
import jar.shared.generated.resources.home_status_opened
import jar.shared.generated.resources.home_title_accent
import jar.shared.generated.resources.home_title_prefix
import jar.shared.generated.resources.home_you
import jar.shared.generated.resources.jar_add_note
import jar.shared.generated.resources.jar_inside_none
import jar.shared.generated.resources.jar_who_count
import jar.shared.generated.resources.offline_last_seen
import jar.shared.generated.resources.prompt_accent
import jar.shared.generated.resources.prompt_after
import jar.shared.generated.resources.prompt_prefix
import jar.shared.generated.resources.retry
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Home: a little world of jars standing on shelves, and one quiet question that starts a memory. */
@Composable
fun HomeScreen(
    model: HomeModel, now: Instant, myName: String, myAvatar: String,
    onTab: (Tab) -> Unit, onOpenJar: (String) -> Unit, onAdd: () -> Unit, onNewJar: () -> Unit, onHaveCode: () -> Unit,
    focusJar: String? = null, onFocused: () -> Unit = {}, said: Notice? = null,
    refused: List<NoteDraft> = emptyList(), onCopy: (String) -> Unit = {}, onDeleteRefused: (NoteDraft) -> Unit = {},
) {
    val state by model.state.collectAsStateWithLifecycle()
    HomeContent(state, now, myName, myAvatar, onTab, onOpenJar, onAdd, onNewJar, onHaveCode, { model.refresh() }, focusJar, onFocused, said, refused, onCopy, onDeleteRefused)
}

/** The time Home works from: read again every [every], whenever the app comes back to the front, and with each new list [seen]. */
@Composable
fun rememberNow(clock: Clock = Clock.System, every: Duration = 1.minutes, seen: Any? = null): Instant {
    var now by remember(seen) { mutableStateOf(clock.now()) }
    LaunchedEffect(clock, every, seen) { while (true) { delay(every); now = clock.now() } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { now = clock.now() }
    return now
}

@Composable
fun HomeContent(
    state: HomeState, now: Instant, myName: String, myAvatar: String = "",
    onTab: (Tab) -> Unit = {}, onOpenJar: (String) -> Unit = {}, onAdd: () -> Unit = {}, onNewJar: () -> Unit = {}, onHaveCode: () -> Unit = {}, onRetry: () -> Unit = {},
    /** A jar to bring on screen (after joining one for two); [onFocused] runs once it has been. */
    focusJar: String? = null, onFocused: () -> Unit = {},
    /** What became of something done on a screen the person has left since. */
    said: Notice? = null,
    /** My memories that could not be added, and whose jar is not here to show them. */
    refused: List<NoteDraft> = emptyList(), onCopy: (String) -> Unit = {}, onDeleteRefused: (NoteDraft) -> Unit = {},
) {
    val shelves = state.jars.chunked(PER_SHELF)
    val list = rememberLazyListState()
    LaunchedEffect(focusJar, state.jars) {
        val at = shelves.indexOfFirst { row -> row.any { it.id == focusJar } }
        if (focusJar != null && at >= 0) { list.scrollToItem(at + 1); onFocused() } // Over the shelves: everything else, as one item.
    }
    val side = Modifier.padding(horizontal = JarDims.listPad)
    Backdrop {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(bottom = JarDims.tight)) {
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(top = JarDims.gap, bottom = JarDims.gap), verticalArrangement = Arrangement.spacedBy(GAP)) {
                item(key = "head") {
                    Column(side, verticalArrangement = Arrangement.spacedBy(GAP)) {
                        Head(state, now, myName, myAvatar, { onTab(Tab.Profile) }, onRetry)
                        refused.forEach { key(it.id) { RefusedOnHome(it, onCopy, onDeleteRefused) } }
                        if (state.jars.isNotEmpty()) {
                            Prompt(onAdd)
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                                GroupLabel(stringResource(Res.string.home_jars))
                                ActionChip(stringResource(Res.string.home_new_jar), onNewJar) { PathIcon(ICON_PLUS, it, 15.dp, 2.4f) }
                            }
                        }
                    }
                }
                items(shelves, key = { row -> row.joinToString { it.id } }, contentType = { "shelf" }) { row ->
                    ShelfOf(row.size, alone = state.jars.size == 1) { i -> Spot(row[i], now) { onOpenJar(row[i].id) } }
                }
                when {
                    state.loading -> items(if (state.jars.isEmpty()) 2 else 1) { LoadingShelf(Modifier.let { m -> if (it == 0) m.loading(stringResource(Res.string.home_loading)) else m.clearAndSetSemantics { } }) }
                    // A failed load with nothing cached says so and offers to try again, not "Make your first jar".
                    state.jars.isEmpty() && state.error == null -> item { Empty(onNewJar, onHaveCode, side) }
                }
            }
            said?.let { Said(it.text(), side.padding(vertical = JarDims.tight)) }
            BottomBar(Tab.Home, onTab, Modifier.padding(horizontal = JarDims.gap))
        }
    }
}

private val GAP = 14.dp
private const val PER_SHELF = 2
private val JAR = 132.dp
/** Where the shelf's top is under a jar of [JAR]: its foot stands a little way in. */
private val SHELF_TOP = JAR * 1.3f - 11.dp

@Composable
private fun Head(state: HomeState, now: Instant, myName: String, myAvatar: String, onProfile: () -> Unit, onRetry: () -> Unit) {
    val muted = Theme.type.body.copy(color = Theme.colors.inkMuted)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            AccentHeading(stringResource(Res.string.home_title_prefix), stringResource(Res.string.home_title_accent))
            about(state, now)?.let { Text(it, style = muted) }
            if (state.offline) Text(stringResource(Res.string.offline_last_seen), style = muted.copy(fontSize = 14.sp))
            state.error?.let {
                Text(it.text(), style = Theme.type.body)
                ActionChip(stringResource(Res.string.retry), onRetry)
            }
        }
        val me = stringResource(Res.string.home_you, myName)
        Box(Modifier.size(50.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onProfile).semantics { contentDescription = me }) { Face(myAvatar, myName, size = 50.dp) }
    }
}

/** How the year is going, in one line. Never what is missing from it. */
@Composable
private fun about(state: HomeState, now: Instant): String? {
    val jars = state.jars
    val kept = jars.sumOf { it.memoriesInside(now) }
    return when {
        jars.any { it.isOpened(now) } -> stringResource(Res.string.home_open_now)
        // A list from before the opening: the new one is on its way.
        Openings.next(now - 7.days) <= now && jars.any { it.nextOpening <= now } -> stringResource(Res.string.home_opening)
        state.loading && jars.isEmpty() || state.error != null -> null
        kept == 0 -> stringResource(Res.string.home_fresh)
        kept == 1 -> stringResource(Res.string.home_kept_one)
        else -> stringResource(Res.string.home_kept, kept)
    }
}

/** One question, and the way to answer it. */
@Composable
private fun Prompt(onAdd: () -> Unit) {
    val c = Theme.colors
    val prompt = stringResource(Res.string.prompt_prefix) + stringResource(Res.string.prompt_accent) + stringResource(Res.string.prompt_after)
    Row(
        Modifier.fillMaxWidth().paperCard().clickable(role = Role.Button, onClick = onAdd).padding(start = 18.dp, top = 10.dp, end = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(prompt, style = Theme.type.note.copy(fontSize = 24.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold))
            Text(stringResource(Res.string.jar_add_note), style = Theme.type.small.copy(color = c.inkMuted))
        }
        Box(Modifier.size(50.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) { PathIcon(ICON_PLUS, c.onAccent, 22.dp, 2.3f) }
    }
}

/** [count] things side by side on a wooden shelf that runs off both sides of the screen. The [alone] jar of a small world stands in the middle. */
@Composable
private fun ShelfOf(count: Int, modifier: Modifier = Modifier, alone: Boolean = false, spot: @Composable (Int) -> Unit) = Box(modifier.fillMaxWidth()) {
    Shelf(Modifier.padding(top = SHELF_TOP))
    Row(Modifier.fillMaxWidth().padding(horizontal = JarDims.listPad)) {
        repeat(if (alone) 1 else PER_SHELF) { Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) { if (it < count) spot(it) } }
    }
}

/** A jar on the shelf, its name under it. */
@Composable
private fun Spot(jar: HomeJar, now: Instant, onOpen: () -> Unit) {
    val c = Theme.colors
    val count = jar.memoriesInside(now)
    val status = when {
        jar.isOpened(now) -> stringResource(Res.string.home_status_opened)
        jar.needsFriend -> stringResource(Res.string.home_invite_friend)
        else -> null
    }
    Column(
        // The room below keeps the rounded corners off the last line.
        Modifier.fillMaxWidth().clip(RowShape).clickable(onClickLabel = stringResource(Res.string.home_open_jar, jar.title()), role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) {}.padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        JarPicture(count, jarLook(jar.id), "", Modifier.width(JAR))
        Spacer(Modifier.height(19.dp))
        Text(
            jar.title(), style = Theme.type.body.copy(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
        )
        val who = jar.who()
        val inside = if (count == 0) stringResource(Res.string.jar_inside_none) else memoryCount(count)
        val whole = if (who == null) inside else stringResource(Res.string.jar_who_count, who, inside)
        Text(
            if (who == null || count == 0) whole else stringResource(Res.string.jar_who_count, who, count.toString()), Modifier.semantics { contentDescription = whole },
            style = Theme.type.small.copy(color = c.inkMuted, textAlign = TextAlign.Center),
        )
        if (status != null) Text(status, style = Theme.type.small.copy(fontWeight = FontWeight.SemiBold, color = c.accent, textAlign = TextAlign.Center))
    }
}

@Composable
private fun LoadingShelf(modifier: Modifier) = ShelfOf(PER_SHELF, modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 24.dp).size(96.dp, SHELF_TOP - 20.dp).skeleton(RoundedCornerShape(28.dp)))
        Spacer(Modifier.height(30.dp))
        Box(Modifier.size(104.dp, 14.dp).skeleton())
        Spacer(Modifier.height(8.dp))
        Box(Modifier.size(76.dp, 11.dp).skeleton())
    }
}

@Composable
private fun Empty(onMakeFirst: () -> Unit, onHaveCode: () -> Unit, side: Modifier) = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Shelf(Modifier.padding(top = 247.dp))
        JarPicture(0, JarLook(), "", Modifier.width(200.dp))
    }
    AccentHeading(stringResource(Res.string.home_empty_prefix), stringResource(Res.string.home_empty_accent), side, size = 31.sp)
    Text(stringResource(Res.string.home_empty_body, openingDay()), side.widthIn(max = 340.dp), style = Theme.type.body.copy(color = Theme.colors.inkMuted, textAlign = TextAlign.Center))
    PrimaryButton(stringResource(Res.string.home_make_first), onMakeFirst, side.padding(top = JarDims.tight), icon = { PathIcon(ICON_PLUS, it, 17.dp, 2.4f) })
    TextAction(stringResource(Res.string.home_have_code), onHaveCode)
}
