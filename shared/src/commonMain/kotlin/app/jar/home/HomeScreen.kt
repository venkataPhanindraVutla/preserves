package app.jar.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.circle.Circle
import app.jar.jar.HomeJar
import app.jar.jar.JarArt
import app.jar.jar.PromptHeading
import app.jar.jar.circleShareText
import app.jar.jar.duoShareText
import app.jar.jar.short
import app.jar.note.Visibility
import app.jar.seal.Openings
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CalmShapes
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.TextAction
import app.jar.ui.label
import app.jar.ui.openingDate
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.glass
import jar.shared.generated.resources.*
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** Home: this week's jar first, one page per jar, and a last page to start another. */
@Composable
fun HomeScreen(
    model: HomeModel, now: Instant, myName: String, circles: List<Circle>,
    onCircles: () -> Unit, onProfile: () -> Unit, onOpenJar: (String) -> Unit, onDrop: (HomeJar) -> Unit,
    onShare: (String) -> Unit, onNewJar: () -> Unit, onHaveCode: () -> Unit,
    focusJar: String? = null, onFocused: () -> Unit = {},
) {
    val state by model.state.collectAsStateWithLifecycle()
    HomeContent(state, now, myName, onCircles, onProfile, onOpenJar, onDrop, onShare, onNewJar, onNewJar, onHaveCode, circles, focusJar, onFocused)
}

/** The time Home works from: read again every [every] and whenever the app comes back to the front. */
@Composable
fun rememberNow(clock: Clock = Clock.System, every: Duration = 1.minutes): Instant {
    var now by remember { mutableStateOf(clock.now()) }
    LaunchedEffect(clock, every) { while (true) { delay(every); now = clock.now() } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { now = clock.now() }
    return now
}

@Composable
fun HomeContent(
    state: HomeState, now: Instant, myName: String,
    onCircles: () -> Unit, onProfile: () -> Unit, onOpenJar: (String) -> Unit, onDrop: (HomeJar) -> Unit,
    onShare: (String) -> Unit, onNewJar: () -> Unit, onMakeFirst: () -> Unit, onHaveCode: () -> Unit,
    circles: List<Circle> = emptyList(),
    /** A jar to bring on screen (after joining a duo); [onFocused] runs once it has been. */
    focusJar: String? = null, onFocused: () -> Unit = {},
) {
    val c = Theme.colors
    val waiting = state.jars.count { !it.myDropped }
    val pager = rememberPagerState(state.firstPage) { state.jars.size + 1 }
    var placed by remember { mutableStateOf(state.jars.isNotEmpty()) }
    LaunchedEffect(state.jars.isNotEmpty()) { if (!placed && state.jars.isNotEmpty()) { pager.scrollToPage(state.firstPage); placed = true } }
    // A refresh re-sorts the jars: keep the one on screen in view (the last page, to start another, is NEW_PAGE).
    var onScreen by remember { mutableStateOf<String?>(null) }
    val jarsNow by rememberUpdatedState(state.jars)
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { p -> if (jarsNow.isNotEmpty()) onScreen = jarsNow.getOrNull(p)?.id ?: NEW_PAGE } }
    LaunchedEffect(state.jars) {
        val at = when (val id = onScreen) {
            null -> -1
            NEW_PAGE -> state.jars.size
            else -> state.jars.indexOfFirst { it.id == id }
        }
        if (at >= 0 && at != pager.currentPage && placed) pager.scrollToPage(at)
    }
    LaunchedEffect(focusJar, state.jars) {
        val at = state.jars.indexOfFirst { it.id == focusJar }
        if (focusJar != null && at >= 0) { pager.scrollToPage(at); onScreen = focusJar; onFocused() }
    }
    Backdrop({ CalmShapes() }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = JarDims.screenPad).padding(top = JarDims.tight), verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.defaultMinSize(minHeight = JarDims.touch).glass(PillShape, lift = false).clickable(role = Role.Button, onClick = onCircles).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Text(stringResource(Res.string.home_circles), style = Theme.type.body) }
                Box(Modifier.weight(1f))
                val desc = stringResource(Res.string.home_profile_desc)
                Box(
                    Modifier.size(JarDims.touch).clickable(role = Role.Button, onClick = onProfile).semantics { contentDescription = desc },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(44.dp).background(c.mustard, CircleShape).border(3.dp, c.paper, CircleShape), contentAlignment = Alignment.Center) {
                        Text(myName.take(1).uppercase(), style = Theme.type.title)
                    }
                }
            }
            if (state.offline) Text(stringResource(Res.string.offline_last_seen), style = Theme.type.small.copy(color = c.inkMuted))
            state.error?.let { Text(it.text(), style = Theme.type.body) }
            if (state.jars.isEmpty()) {
                // A failed load with nothing cached shows the notice above, not "Make your first jar".
                if (!state.loading && state.error == null) Empty(now, onMakeFirst, onHaveCode, Modifier.weight(1f))
                else Box(Modifier.weight(1f))
            } else {
                Text(
                    when (waiting) {
                        0 -> stringResource(Res.string.home_line_none)
                        1 -> stringResource(Res.string.home_line_one)
                        else -> stringResource(Res.string.home_line_many, waiting)
                    },
                    style = Theme.type.label,
                )
                HorizontalPager(pager, Modifier.weight(1f), pageSpacing = JarDims.gap) { page ->
                    if (page < state.jars.size) JarPage(state.jars[page], now, myName, circles, onOpenJar, onDrop, onShare)
                    else NewJarPage(onNewJar)
                }
                val total = state.jars.size
                val dots = if (pager.currentPage < total) stringResource(Res.string.home_dots, pager.currentPage + 1, total) else stringResource(Res.string.home_new_jar)
                Row(
                    Modifier.fillMaxWidth().height(JarDims.touch).semantics(mergeDescendants = true) { contentDescription = dots },
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(total + 1) { i ->
                        val on = i == pager.currentPage
                        Box(Modifier.size(if (on) 20.dp else 8.dp, 8.dp).background(if (on) c.ink else c.ink.copy(alpha = 0.3f), PillShape))
                    }
                }
            }
        }
    }
}

@Composable
private fun JarPage(jar: HomeJar, now: Instant, myName: String, circles: List<Circle>, onOpenJar: (String) -> Unit, onDrop: (HomeJar) -> Unit, onShare: (String) -> Unit) {
    val c = Theme.colors
    val opening = maxOf(now, Openings.start)
    val context = when {
        jar.circleName != null -> jar.circleName
        jar.visibility == Visibility.Duo -> jar.partnerName?.let { stringResource(Res.string.home_with, it) } ?: stringResource(Res.string.home_waiting_friend)
        else -> stringResource(Res.string.home_just_you)
    }
    val label = jar.name ?: jar.kind.label()
    val who = when (jar.visibility) {
        Visibility.Circle -> stringResource(Res.string.home_who_circle)
        Visibility.Duo -> stringResource(Res.string.home_who_duo)
        Visibility.Private -> stringResource(Res.string.who_private)
    }
    val full = jar.visibility == Visibility.Duo && jar.memberCount >= 2
    val invite: String? = if (full) null else when (jar.visibility) {
        Visibility.Duo -> duoShareText(jar.toJar(), myName, now)
        Visibility.Circle -> circles.firstOrNull { it.id == jar.circleId }?.let { circleShareText(it, myName, now) }
        Visibility.Private -> null
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
        Text(stringResource(Res.string.home_label, label, context).uppercase(), style = Theme.type.label.copy(color = c.terracotta))
        PromptHeading(jar.kind)
        Text(stringResource(Res.string.home_who_line, who, openingDate(opening)), style = Theme.type.small.copy(color = c.inkMuted))
        Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
            val year = Openings.start.toLocalDateTime(Openings.zone).year
            JarArt(
                0.1f + 0.5f * jar.droppedCount / jar.memberCount.coerceAtLeast(1),
                stringResource(Res.string.jar_tag_kind, jar.kind.label(), year),
                stringResource(Res.string.home_open_jar, jar.kind.label()),
                Modifier.height(250.dp).clickable(role = Role.Button) { onOpenJar(jar.id) },
            )
        }
        Row(
            Modifier.fillMaxWidth().glass(PaneShape).padding(start = JarDims.panePad, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.home_dropped, jar.droppedCount, jar.memberCount), Modifier.weight(1f), style = Theme.type.body)
            if (invite != null) TextAction(
                stringResource(if (jar.visibility == Visibility.Duo) Res.string.duo_share else Res.string.circle_invite), { onShare(invite) },
            )
        }
        val started = now >= Openings.start
        PrimaryButton(
            if (started) stringResource(Res.string.home_drop) else stringResource(Res.string.home_opens_in, (Openings.start - now).short()),
            { onDrop(jar) }, enabled = started,
        )
        Text(
            if (jar.myDropped && jar.myLastNote != null) stringResource(Res.string.home_status_last, relative(jar.myLastNote, now))
            else stringResource(Res.string.home_status_waiting),
            Modifier.fillMaxWidth(), style = Theme.type.small.copy(color = c.inkMuted), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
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
private fun NewJarPage(onNewJar: () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(JarDims.gap, Alignment.CenterVertically)) {
        AccentHeading(stringResource(Res.string.newjar_title_prefix), stringResource(Res.string.newjar_title_accent))
        Text(stringResource(Res.string.home_new_sub), style = Theme.type.body.copy(color = Theme.colors.inkMuted))
        PrimaryButton(stringResource(Res.string.home_new_jar), onNewJar)
    }
}

@Composable
private fun Empty(now: Instant, onMakeFirst: () -> Unit, onHaveCode: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(JarDims.tight, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            JarArt(0f, stringResource(Res.string.home_new_jar), stringResource(Res.string.home_empty_accent), Modifier.width(170.dp))
            AccentHeading(stringResource(Res.string.home_empty_prefix), stringResource(Res.string.home_empty_accent))
            Text(stringResource(Res.string.home_empty_body, openingDate(maxOf(now, Openings.start))), style = Theme.type.body.copy(color = Theme.colors.inkMuted))
        }
        PrimaryButton(stringResource(Res.string.home_make_first), onMakeFirst)
        TextAction(stringResource(Res.string.home_have_code), onHaveCode, Modifier.align(Alignment.CenterHorizontally))
    }
}

private const val NEW_PAGE = "\u0000new"
