package app.jar.jar

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.note.NoteRepository
import app.jar.note.OpenedNote
import app.jar.note.Visibility
import app.jar.note.VoicePlayer
import app.jar.seal.Openings
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.Face
import app.jar.ui.components.LoadFailed
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.TextAction
import app.jar.ui.memoryCount
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.title
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.back
import jar.shared.generated.resources.months_full
import jar.shared.generated.resources.opened_and
import jar.shared.generated.resources.opened_count_from
import jar.shared.generated.resources.opened_count_private
import jar.shared.generated.resources.opened_date_short
import jar.shared.generated.resources.opened_friend
import jar.shared.generated.resources.opened_go_jar
import jar.shared.generated.resources.opened_load_failed
import jar.shared.generated.resources.opened_many
import jar.shared.generated.resources.opened_start
import jar.shared.generated.resources.opened_title_accent
import jar.shared.generated.resources.opened_title_prefix
import jar.shared.generated.resources.opened_you
import jar.shared.generated.resources.opening
import kotlin.random.Random
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/** "14 July". */
@Composable
internal fun dateText(at: Instant): String {
    val z = at.toLocalDateTime(Openings.zone)
    return stringResource(Res.string.opened_date_short, z.day, stringArrayResource(Res.array.months_full)[z.month.ordinal])
}

internal fun yearOf(at: Instant) = at.toLocalDateTime(Openings.zone).year.toString()

/** Who wrote a memory, as the middle of a sentence: "From a friend", "Photo from you". */
@Composable
internal fun authorLabel(n: OpenedNote, me: String): String =
    if (n.authorId == me) stringResource(Res.string.opened_you).lowercase() else n.authorName ?: stringResource(Res.string.opened_friend).lowercase()

/**
 * One [opening] of a jar: whose memories are in it, and the way into them. The same screen on the night it opens and any year after.
 * [onGoToJar] leads to the jar as it is now; null leaves that out. [seed] picks the shuffled order.
 */
@Composable
fun OpenedScreen(
    jar: HomeJar, opening: Opening, me: String, now: Instant, notes: NoteRepository, voice: VoicePlayer,
    onBack: () -> Unit, onGoToJar: (() -> Unit)? = null,
    backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
    seed: () -> Long = { Random.nextLong() },
    hidden: suspend () -> Set<String> = { emptySet() },
) {
    val c = Theme.colors
    val scope = rememberCoroutineScope()
    val model = remember(jar.id, opening.openedAt) { OpenedModel(jar.id, opening.openedAt, notes, scope, hidden) }
    val state by model.state.collectAsStateWithLifecycle()
    var reading by remember { mutableStateOf(false) }
    backHandler(reading) { reading = false }
    val ready = (state as? OpenedState.Ready)?.takeIf { it.notes.isNotEmpty() }
    if (reading && ready != null) return Reader(
        ready, jar.title(), me, notes, voice,
        onClose = { reading = false }, onShuffle = { model.shuffle(seed()) }, onPrevious = model::previous, onNext = model::next,
    )
    Backdrop {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = JarDims.screenPad).padding(top = JarDims.tight, bottom = JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                BackChevron(onBack, stringResource(Res.string.back))
                if (onGoToJar != null) TextAction(stringResource(Res.string.opened_go_jar), onGoToJar)
            }
            BoxWithConstraints(Modifier.weight(1f)) {
                val art = minOf(maxWidth, maxHeight * 0.62f)
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(painterResource(Res.drawable.opening), null, Modifier.height(art), contentScale = ContentScale.Fit)
                    if (now < opening.openedAt + 7.days) AccentHeading(stringResource(Res.string.opened_title_prefix), stringResource(Res.string.opened_title_accent), align = TextAlign.Center)
                    else AccentHeading(jar.title() + ", ", yearOf(opening.openedAt), align = TextAlign.Center)
                    val writers = ready?.let { writers(it.notes, me) }.orEmpty()
                    Text(inside(jar, ready?.notes?.size ?: opening.notes, writers), style = Theme.type.body.copy(color = c.inkMuted, textAlign = TextAlign.Center))
                    if (jar.visibility != Visibility.Private && writers.isNotEmpty()) Faces(writers)
                    if (state is OpenedState.Error) LoadFailed(stringResource(Res.string.opened_load_failed), model::retry)
                }
            }
            PrimaryButton(stringResource(Res.string.opened_start), { model.start(); reading = true }, enabled = ready != null)
        }
    }
}

/** "12 memories in Our moments, from you and Priya". */
@Composable
private fun inside(jar: HomeJar, count: Int, writers: List<Writer>): String {
    val n = memoryCount(count)
    if (jar.visibility == Visibility.Private || writers.isEmpty()) return stringResource(Res.string.opened_count_private, n, jar.title())
    val names = writers.sortedBy { !it.isMe }.map { if (it.isMe) stringResource(Res.string.opened_you).lowercase() else it.name ?: stringResource(Res.string.opened_friend).lowercase() }
    val who = when {
        names.size > 4 -> stringResource(Res.string.opened_many, names.size)
        names.size == 1 -> names[0]
        else -> stringResource(Res.string.opened_and, names.dropLast(1).joinToString(", "), names.last())
    }
    return stringResource(Res.string.opened_count_from, n, jar.title(), who)
}

/** Their characters, overlapping a little. Decorative: the line above names them. */
@Composable
private fun Faces(writers: List<Writer>) = Row(horizontalArrangement = Arrangement.spacedBy((-9).dp)) {
    writers.take(7).forEach { Face(it.avatar.orEmpty(), it.name.orEmpty(), size = 42.dp) }
}
