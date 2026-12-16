package app.jar.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.jar.HomeJar
import app.jar.jar.JarArt
import app.jar.jar.RefusedOnHome
import app.jar.jar.duoShareText
import app.jar.jar.isOpened
import app.jar.account.Notice
import app.jar.jar.level
import app.jar.note.NoteDraft
import app.jar.note.Visibility
import app.jar.seal.Openings
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.ActionChip
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CornerSun
import app.jar.ui.components.GroupLabel
import app.jar.ui.components.ICON_GROUPS
import app.jar.ui.components.ICON_PLUS
import app.jar.ui.components.PathIcon
import app.jar.ui.components.PlusButton
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.Said
import app.jar.ui.components.loading
import app.jar.ui.components.skeleton
import app.jar.ui.label
import app.jar.ui.openingDate
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.paperCard
import app.jar.ui.whoLine
import jar.shared.generated.resources.*
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.delay
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Home: every jar as a row in its section, the ones to read or fill first. */
@Composable
fun HomeScreen(
    model: HomeModel, now: Instant, myName: String,
    onGroups: () -> Unit, onProfile: () -> Unit, onOpenJar: (String) -> Unit, onDrop: (HomeJar) -> Unit,
    onNewJar: () -> Unit, onHaveCode: () -> Unit, onShare: (String) -> Unit,
    focusJar: String? = null, onFocused: () -> Unit = {}, said: Notice? = null,
    refused: List<NoteDraft> = emptyList(), onCopy: (String) -> Unit = {}, onDeleteRefused: (NoteDraft) -> Unit = {},
) {
    val state by model.state.collectAsStateWithLifecycle()
    HomeContent(state, now, myName, onGroups, onProfile, onOpenJar, onDrop, onNewJar, onHaveCode, onShare, { model.refresh() }, focusJar, onFocused, said, refused, onCopy, onDeleteRefused)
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
    state: HomeState, now: Instant, myName: String,
    onGroups: () -> Unit, onProfile: () -> Unit, onOpenJar: (String) -> Unit, onDrop: (HomeJar) -> Unit,
    onNewJar: () -> Unit, onHaveCode: () -> Unit, onShare: (String) -> Unit, onRetry: () -> Unit,
    /** A jar to bring on screen (after joining a duo); [onFocused] runs once it has been. */
    focusJar: String? = null, onFocused: () -> Unit = {},
    /** What became of something done on a screen the person has left since. */
    said: Notice? = null,
    /** My notes that could not be added, and whose jar is not here to show them. */
    refused: List<NoteDraft> = emptyList(), onCopy: (String) -> Unit = {}, onDeleteRefused: (NoteDraft) -> Unit = {},
) {
    val notAdded: @Composable () -> Unit = { refused.forEach { key(it.id) { RefusedOnHome(it, onCopy, onDeleteRefused) } } }
    // Section headings and jars in one list, so a jar's place in the list is its place on screen.
    val rows: List<Any> = homeSections(state.jars, now).flatMap { (section, jars) -> listOf(section) + jars }
    val list = rememberLazyListState()
    LaunchedEffect(focusJar, state.jars) {
        val at = rows.indexOfFirst { it is HomeJar && it.id == focusJar }
        if (focusJar != null && at >= 0) { list.scrollToItem(at + if (state.loading) 2 else 1); onFocused() } // Over the rows: the opening line, and a placeholder while one more jar is awaited.
    }
    Backdrop({ CornerSun() }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = JarDims.listPad).padding(top = JarDims.tight)) {
            Row(Modifier.fillMaxWidth().heightIn(min = JarDims.touch), verticalAlignment = Alignment.CenterVertically) {
                AccentHeading(stringResource(Res.string.home_title_prefix), stringResource(Res.string.home_title_accent), Modifier.weight(1f), size = 28.sp)
                val desc = stringResource(Res.string.home_profile_desc)
                Box(
                    Modifier.size(JarDims.touch).clip(CircleShape).clickable(role = Role.Button, onClick = onProfile).semantics { contentDescription = desc },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(JarDims.round).background(Theme.colors.ground, CircleShape), contentAlignment = Alignment.Center) {
                        Text(myName.take(1).uppercase(), style = Theme.type.body.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
                    }
                }
            }
            // Everything between the title and the bottom buttons scrolls, the opening line too, so large text never squeezes the jars out.
            val middle = Modifier.weight(1f).padding(bottom = GAP)
            when {
                state.jars.isNotEmpty() -> LazyColumn(middle, list, verticalArrangement = Arrangement.spacedBy(ROW_GAP)) {
                    item { Head(state, now, onRetry, notAdded, Modifier.padding(top = GAP)) }
                    if (state.loading) item(contentType = "loading") { LoadingJar(Modifier.loading(stringResource(Res.string.home_loading))) }
                    // Keyed rows: a refresh that re-sorts keeps the rows on screen where they are.
                    items(rows, key = { if (it is HomeJar) it.id else (it as HomeSection).name }, contentType = { it is HomeJar }) {
                        if (it is HomeJar) JarRow(it, now, myName, onOpenJar, onDrop, onShare)
                        else GroupLabel((it as HomeSection).title(), Modifier.padding(vertical = GAP - ROW_GAP))
                    }
                }
                // A failed load with nothing cached says so and offers to try again, not "Make your first jar".
                state.loading || state.error != null -> Column(middle.verticalScroll(rememberScrollState()).padding(top = GAP), verticalArrangement = Arrangement.spacedBy(GAP)) {
                    Head(state, now, onRetry, notAdded)
                    if (state.error == null) LoadingJars()
                }
                else -> Empty(state, now, onNewJar, onRetry, notAdded, middle)
            }
            said?.let { Said(it.text(), Modifier.padding(bottom = GAP)) }
            // Always there, so Groups stays one tap away whatever the list is doing; the empty state offers the invite code here.
            val plainEmpty = state.jars.isEmpty() && !state.loading && state.error == null
            BottomPair(if (plainEmpty) 0.6f else 0.5f, Modifier.padding(bottom = JarDims.gap)) {
                if (plainEmpty) BottomPill(stringResource(Res.string.home_have_code), null, false, onHaveCode)
                else BottomPill(stringResource(Res.string.home_new_jar), ICON_PLUS, true, onNewJar)
                BottomPill(stringResource(Res.string.home_groups), ICON_GROUPS, false, onGroups)
            }
        }
    }
}

private val GAP = 14.dp
private val ROW_GAP = 10.dp

@Composable
private fun HomeSection.title() = stringResource(
    when (this) {
        HomeSection.OpenNow -> Res.string.home_section_open
        HomeSection.Waiting -> Res.string.home_section_waiting
        HomeSection.Added -> Res.string.home_section_added
        HomeSection.NobodyJoined -> Res.string.home_section_nobody
    },
)

/** When the jars open, with the no-signal and error lines and the notes [notAdded] under it. */
@Composable
private fun Head(state: HomeState, now: Instant, onRetry: () -> Unit, notAdded: @Composable () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(GAP)) {
        // Wraps before the sun in the corner; on a 393 dp phone the line still fits whole.
        Column(Modifier.padding(end = 58.dp), verticalArrangement = Arrangement.spacedBy(GAP)) {
            OpeningLine(now, state.jars)
            if (state.offline) Text(stringResource(Res.string.offline_last_seen), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
            state.error?.let {
                Text(it.text(), style = Theme.type.body)
                ActionChip(stringResource(Res.string.retry), onRetry)
            }
        }
        notAdded()
    }
}

/** "All jars open 31 December, 8 pm, in 15 days". In the week after an opening it is the next one, or that they are opening while [jars] is a list from before it. */
@Composable
private fun OpeningLine(now: Instant, jars: List<HomeJar>) {
    val body = Theme.type.body.copy(color = Theme.colors.inkMuted)
    val open = jars.any { it.isOpened(now) }
    val week = Openings.next(now - 7.days) <= now
    if (!open && week && jars.any { it.nextOpening <= now }) return Text(stringResource(Res.string.home_opening), style = body)
    val next = open || week
    val from = maxOf(now, Openings.start)
    val days = now.toLocalDateTime(Openings.zone).date.daysUntil(Openings.next(from).toLocalDateTime(Openings.zone).date)
    val date = when (days) {
        0 -> stringResource(Res.string.home_opens_today)
        1 -> stringResource(Res.string.home_opens_tomorrow)
        else -> openingDate(from)
    }
    val line = if (days <= 1) stringResource(if (next) Res.string.home_next else Res.string.home_open, date)
    else stringResource(if (next) Res.string.home_next_in else Res.string.home_open_in, date, days)
    val at = line.indexOf(date)
    Text(
        buildAnnotatedString {
            append(line)
            if (at >= 0) addStyle(SpanStyle(color = Theme.colors.ink, fontWeight = FontWeight.SemiBold), at, at + date.length)
        },
        style = body,
    )
}

@Composable
private fun JarRow(jar: HomeJar, now: Instant, myName: String, onOpenJar: (String) -> Unit, onDrop: (HomeJar) -> Unit, onShare: (String) -> Unit) {
    val c = Theme.colors
    val title = jar.name ?: jar.kind.label()
    val opened = jar.isOpened(now)
    val openDesc = stringResource(Res.string.home_open_jar, title)
    // The whole row opens the jar; its button is a target of its own inside it.
    Row(
        Modifier.fillMaxWidth().paperCard().clickable(onClickLabel = openDesc, role = Role.Button) { onOpenJar(jar.id) }.padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        JarArt(jar.level(now), "", "", Modifier.width(44.dp))
        Column(Modifier.weight(1f).padding(start = 3.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title, style = Theme.type.title.copy(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
                // Two lines hold any name at the normal size; larger text gets the lines it needs.
                maxLines = if (LocalDensity.current.fontScale > 1f) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
            )
            Text(whoLine(jar.kind, jar.name != null, jar.visibility, jar.circleName, jar.partnerName), style = Theme.type.small.copy(color = c.inkMuted))
            Text(
                status(jar, now, opened),
                style = Theme.type.small.copy(fontWeight = FontWeight.Medium, color = if (opened) c.tealText else if (jar.myDropped || jar.needsFriend) c.inkMuted else c.terracottaText),
            )
        }
        when {
            opened -> ActionChip(stringResource(Res.string.home_read), { onOpenJar(jar.id) }, filled = true, description = stringResource(Res.string.home_read_desc, title))
            jar.needsFriend -> {
                val text = duoShareText(jar.toJar(), myName, now)
                ActionChip(stringResource(Res.string.home_invite), { onShare(text) }, description = stringResource(Res.string.home_invite_desc, title))
            }
            else -> PlusButton(stringResource(Res.string.home_add_desc, title), { onDrop(jar) }, filled = !jar.myDropped)
        }
    }
}

/** The row's last line: what there is to read, who to invite, or how this week is going. Someone alone in a jar never reads "0 of 1". */
@Composable
private fun status(jar: HomeJar, now: Instant, opened: Boolean): String = when {
    opened -> if (jar.openedCount == 1) stringResource(Res.string.home_status_opened_one) else stringResource(Res.string.home_status_opened, jar.openedCount)
    jar.needsFriend -> stringResource(Res.string.home_status_invite)
    jar.visibility == Visibility.Circle && jar.memberCount > 1 -> stringResource(Res.string.home_status_group, jar.droppedCount, jar.memberCount)
    jar.visibility == Visibility.Duo && jar.partnerName != null && jar.droppedCount > (if (jar.myDropped) 1 else 0) -> stringResource(Res.string.home_status_friend, jar.partnerName)
    jar.myLastNote != null -> stringResource(Res.string.home_status_mine, relative(jar.myLastNote, now))
    else -> stringResource(if (jar.myDropped) Res.string.home_section_added else Res.string.home_status_waiting)
}

/** Four rows' worth of placeholders, the size of the real ones. */
@Composable
private fun LoadingJars() {
    Column(Modifier.loading(stringResource(Res.string.home_loading)), verticalArrangement = Arrangement.spacedBy(ROW_GAP)) {
        Box(Modifier.padding(top = 4.dp, bottom = 8.dp).size(150.dp, 12.dp).skeleton())
        repeat(4) { LoadingJar() }
    }
}

@Composable
private fun LoadingJar(modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().height(80.dp).paperCard().padding(start = 10.dp, end = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(44.dp, 54.dp).skeleton(RoundedCornerShape(12.dp)))
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth(0.62f).height(15.dp).skeleton())
        Box(Modifier.fillMaxWidth(0.46f).height(11.dp).skeleton())
        Box(Modifier.fillMaxWidth(0.54f).height(11.dp).skeleton())
    }
    Box(Modifier.size(JarDims.round).skeleton(CircleShape))
}

/** Two pills side by side, the first with [share] of the width, as tall as each other; one above the other when a word of either would break. */
@Composable
private fun BottomPair(share: Float, modifier: Modifier, pills: @Composable () -> Unit) = Layout(pills, modifier) { (first, second), space ->
    val gap = 10.dp.roundToPx()
    val a = ((space.maxWidth - gap) * share).toInt()
    val b = space.maxWidth - gap - a
    if (first.minIntrinsicWidth(space.maxHeight) <= a && second.minIntrinsicWidth(space.maxHeight) <= b) {
        val h = maxOf(first.minIntrinsicHeight(a), second.minIntrinsicHeight(b))
        val placed = listOf(first.measure(Constraints.fixed(a, h)), second.measure(Constraints.fixed(b, h)))
        layout(space.maxWidth, h) { placed[0].placeRelative(0, 0); placed[1].placeRelative(a + gap, 0) }
    } else {
        val placed = listOf(first, second).map { it.measure(Constraints(space.maxWidth, space.maxWidth)) }
        layout(space.maxWidth, placed.sumOf { it.height } + gap) { placed[0].placeRelative(0, 0); placed[1].placeRelative(0, placed[0].height + gap) }
    }
}

@Composable
private fun BottomPill(text: String, icon: String?, filled: Boolean, onClick: () -> Unit) {
    val c = Theme.colors
    val ink = if (filled) c.paper else c.ink
    Row(
        Modifier.heightIn(min = JarDims.touch).clip(PillShape)
            .let { if (filled) it.background(c.ink) else it.border(1.dp, c.ink.copy(alpha = 0.28f), PillShape) }
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) PathIcon(icon, ink, 17.dp, if (icon == ICON_PLUS) 2.4f else 2f)
        Text(text, Modifier.weight(1f, fill = false), style = Theme.type.body.copy(color = ink, fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Medium, textAlign = TextAlign.Center))
    }
}

@Composable
private fun relative(at: Instant, now: Instant): String {
    val days = at.toLocalDateTime(Openings.zone).date.daysUntil(now.toLocalDateTime(Openings.zone).date)
    return when {
        days <= 0 -> stringResource(Res.string.home_today)
        days == 1 -> stringResource(Res.string.home_yesterday)
        else -> stringResource(Res.string.home_days_ago, days)
    }
}

@Composable
private fun Empty(state: HomeState, now: Instant, onMakeFirst: () -> Unit, onRetry: () -> Unit, notAdded: @Composable () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val room = maxHeight
            var head by remember { mutableIntStateOf(0) }
            // The last, empty child centres the picture and words in what the line above leaves.
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = GAP), verticalArrangement = Arrangement.SpaceBetween) {
                Head(state, now, onRetry, notAdded, Modifier.onSizeChanged { head = it.height })
                Column(Modifier.fillMaxWidth().padding(top = GAP), verticalArrangement = Arrangement.spacedBy(JarDims.tight), horizontalAlignment = Alignment.CenterHorizontally) {
                    // The picture shrinks on a short screen (heading and text need about 150 dp); the scroll stays for large fonts.
                    // Sized while laying out, after the line above it has been measured.
                    val art = Modifier.layout { measurable, constraints ->
                        val width = ((room - GAP * 2 - head.toDp() - 150.dp) / 1.32f).coerceIn(70.dp, 170.dp).roundToPx()
                        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                    }
                    JarArt(0f, stringResource(Res.string.home_new_jar), stringResource(Res.string.home_empty_accent), art)
                    AccentHeading(stringResource(Res.string.home_empty_prefix), stringResource(Res.string.home_empty_accent), size = 28.sp)
                    Text(stringResource(Res.string.home_empty_body, openingDate(maxOf(now, Openings.start))), style = Theme.type.body.copy(color = Theme.colors.inkMuted, textAlign = TextAlign.Center))
                }
                Spacer(Modifier)
            }
        }
        PrimaryButton(stringResource(Res.string.home_make_first), onMakeFirst)
    }
}
