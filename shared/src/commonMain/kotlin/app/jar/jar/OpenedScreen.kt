package app.jar.jar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.note.NoteRepository
import app.jar.note.OpenedNote
import app.jar.note.VoicePlayer
import app.jar.note.Visibility
import app.jar.seal.Openings
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.GlassButton
import app.jar.ui.components.LoadFailed
import app.jar.ui.components.PersonDot
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.Rays
import app.jar.ui.components.Sun
import app.jar.ui.components.TextAction
import app.jar.ui.label
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.glass
import app.jar.ui.theme.paperCard
import jar.shared.generated.resources.*
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random
import kotlin.time.Instant

/** "OPENED 31 DECEMBER, 8 PM" (or without the time), from the opening in Kolkata time. */
@Composable
internal fun openedLabel(at: Instant, withTime: Boolean): String {
    val z = at.toLocalDateTime(Openings.zone)
    val month = stringArrayResource(Res.array.months_full)[z.month.ordinal]
    if (!withTime) return stringResource(Res.string.opened_label_day, z.day, month).uppercase()
    val h = if (z.hour % 12 == 0) 12 else z.hour % 12
    val half = stringResource(if (z.hour < 12) Res.string.opened_am else Res.string.opened_pm)
    // Openings are on the hour, so there is no minutes form.
    return stringResource(Res.string.opened_label_time, z.day, month, stringResource(Res.string.opened_time, h, half)).uppercase()
}

/** "12 Feb" or "30 June 2027". */
@Composable
internal fun dateText(at: Instant, full: Boolean): String {
    val z = at.toLocalDateTime(Openings.zone)
    return if (full) stringResource(Res.string.opened_date_full, z.day, stringArrayResource(Res.array.months_full)[z.month.ordinal], z.year)
    else stringResource(Res.string.opened_date_short, z.day, stringArrayResource(Res.array.months_short)[z.month.ordinal])
}

/** Who wrote a note, for "From ..." and a photo's description. */
@Composable
internal fun authorLabel(n: OpenedNote, me: String): String =
    if (n.authorId == me) stringResource(Res.string.opened_you) else n.authorName ?: stringResource(Res.string.opened_friend)

/**
 * A jar in its week of being opened: counts, who wrote, and the way into the reader. "Go to the jar" opens the normal jar screen,
 * where the notes still editable live. [jar] must be opened ([HomeJar.isOpened]). [seed] picks the shuffled order.
 */
@Composable
fun OpenedScreen(
    jar: HomeJar, me: String, now: Instant, notes: NoteRepository, voice: VoicePlayer,
    onBack: () -> Unit, onGoToJar: () -> Unit,
    backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
    seed: () -> Long = { Random.nextLong() },
    hidden: suspend () -> Set<String> = { emptySet() },
) {
    val openedAt = checkNotNull(jar.openedAt)
    val scope = rememberCoroutineScope()
    val model = remember(jar.id, openedAt) { OpenedModel(jar.id, openedAt, notes, scope, hidden) }
    val state by model.state.collectAsStateWithLifecycle()
    var reading by remember { mutableStateOf(false) }
    backHandler(reading) { reading = false }
    val ready = state as? OpenedState.Ready
    if (reading && ready != null && ready.notes.isNotEmpty()) {
        Reader(
            ready, jar.name ?: jar.kind.label(), openedAt, me, notes, voice,
            onClose = { reading = false }, onShuffle = { model.shuffle(seed()) }, onPrevious = model::previous, onNext = model::next,
        )
    } else {
        val canRead = ready != null && ready.notes.isNotEmpty()
        Backdrop({ }) {
            Column(Modifier.fillMaxSize().systemBarsPadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    BackChevron(onBack, stringResource(Res.string.back), Theme.colors.ink)
                    TextAction(stringResource(Res.string.opened_go_jar), onGoToJar)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Header(jar, openedAt, state)
                    // The sun and its rays are the jar's own, so they never reach the words above and below it.
                    Box(Modifier.fillMaxWidth().height(290.dp), contentAlignment = Alignment.Center) {
                        Rays()
                        Sun(Modifier.align(Alignment.Center), diameter = 220.dp)
                        JarArt(
                            jarLevel(jar.openedCount), jar.kind.label(),
                            stringResource(Res.string.opened_art_description, jar.openedCount), Modifier.width(176.dp),
                        )
                    }
                    when {
                        state is OpenedState.Error -> LoadFailed(stringResource(Res.string.opened_load_failed), model::retry, Modifier.fillMaxWidth().paperCard().padding(horizontal = 14.dp, vertical = 10.dp))
                        ready != null && ready.notes.isNotEmpty() && jar.visibility != Visibility.Private -> WhoWrote(writers(ready.notes, me))
                    }
                    Text(
                        stringResource(Res.string.opened_next_opening, dateText(Openings.next(maxOf(now, openedAt)), full = true)),
                        Modifier.fillMaxWidth(), style = Theme.type.body.copy(fontSize = 14.sp, color = Theme.colors.inkMuted, textAlign = TextAlign.Center),
                    )
                }
                PrimaryButton(stringResource(Res.string.opened_start), { model.start(); reading = true }, enabled = canRead)
                GlassButton(stringResource(Res.string.opened_shuffled), { model.shuffle(seed()); reading = true }, enabled = canRead)
            }
        }
    }
}

@Composable
private fun Header(jar: HomeJar, openedAt: Instant, state: OpenedState) {
    val c = Theme.colors
    val loaded = (state as? OpenedState.Ready)?.notes?.takeIf { it.isNotEmpty() }
    val parts = buildList {
        when (jar.visibility) {
            Visibility.Circle -> jar.circleName?.let { add(it) }
            Visibility.Duo -> jar.partnerName?.let { add(stringResource(Res.string.home_with, it)) }
            Visibility.Private -> add(stringResource(Res.string.jar_who_only_you))
        }
        if (loaded != null) {
            val n = if (loaded.size == 1) stringResource(Res.string.opened_notes_one) else stringResource(Res.string.opened_notes, loaded.size)
            val people = loaded.map { it.authorId }.distinct().size
            add(
                if (jar.visibility == Visibility.Private) n
                else stringResource(Res.string.opened_notes_from, n, if (people == 1) stringResource(Res.string.jar_who_person) else stringResource(Res.string.jar_who_people, people)),
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(openedLabel(openedAt, withTime = true), style = Theme.type.label.copy(color = c.terracottaText))
        Text(
            jar.name ?: jar.kind.label(), Modifier.semantics { heading() },
            style = Theme.type.title.copy(fontSize = 40.sp, lineHeight = 42.sp, fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (parts.isNotEmpty()) Text(parts.reduce { a, b -> stringResource(Res.string.jar_who_join, a, b) }, style = Theme.type.body.copy(fontSize = 15.sp, color = c.inkMuted))
    }
}

/** Initials with "{name} N". It wraps, so ten people still fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhoWrote(people: List<Writer>) {
    val c = Theme.colors
    val you = stringResource(Res.string.opened_you)
    val friend = stringResource(Res.string.opened_friend)
    Column(Modifier.fillMaxWidth().glass(PaneShape).padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(Res.string.opened_who_wrote), style = Theme.type.label.copy(color = c.inkMuted))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            people.forEachIndexed { i, w ->
                val shown = if (w.isMe) you else w.name ?: friend
                Column(Modifier.width(64.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PersonDot(w.name ?: shown, i, size = 40.dp)
                    // A long name shortens; the number beside it never does.
                    val small = Theme.type.small.copy(fontSize = 12.sp, color = c.inkMuted)
                    val all = stringResource(Res.string.opened_writer, shown, w.count)
                    Row(Modifier.clearAndSetSemantics { text = AnnotatedString(all) }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(shown, Modifier.weight(1f, fill = false), style = small, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        Text(w.count.toString(), style = small)
                    }
                }
            }
        }
    }
}
