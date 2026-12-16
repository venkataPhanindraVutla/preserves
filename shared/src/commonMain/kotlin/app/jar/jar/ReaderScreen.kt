package app.jar.jar

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.jar.note.NoteRepository
import app.jar.note.OpenedNote
import app.jar.note.VoicePlayer
import app.jar.ui.components.Backdrop
import app.jar.ui.components.PathIcon
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.Rays
import app.jar.ui.components.Sun
import app.jar.ui.components.TextAction
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.LocalMotion
import app.jar.ui.theme.glass
import jar.shared.generated.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

private const val ICON_CLOSE = "M6 6l12 12M18 6L6 18"
private const val ICON_BACK = "M15 18l-6-6 6-6"
private const val ICON_SHUFFLE = "M3 7h4l10 10h4M3 17h4l3-3M14 10l3-3h4M18 4l3 3-3 3M18 14l3 3-3 3"

/** One opened note at a time on paper. Close, system Back and the last note's button all go to [onClose]. */
@Composable
internal fun Reader(
    ready: OpenedState.Ready, title: String, openedAt: Instant, me: String, notes: NoteRepository, voice: VoicePlayer,
    onClose: () -> Unit, onShuffle: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
) {
    val c = Theme.colors
    val note = ready.notes[ready.index]
    val last = ready.index == ready.notes.lastIndex
    Backdrop({ }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(ICON_CLOSE, stringResource(Res.string.reader_close), JarDims.touch, onClose)
                Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(openedLabel(openedAt, withTime = false), style = Theme.type.label.copy(color = c.ink, textAlign = TextAlign.Center), maxLines = 2)
                    Text(title, Modifier.semantics { heading() }, style = Theme.type.small.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                RoundIcon(ICON_SHUFFLE, stringResource(Res.string.reader_shuffle), JarDims.touch, onShuffle)
            }
            Text(
                stringResource(Res.string.reader_position, ready.index + 1, ready.notes.size), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                style = Theme.type.body.copy(fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, fontFeatureSettings = "tnum"),
            )
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                // Behind the paper only: the words above and below it stay on plain ground.
                Box(Modifier.matchParentSize().clipToBounds()) { Rays(); Sun(Modifier.align(Alignment.Center), diameter = 220.dp) }
                // A new key per note: its photo and voice state (and any download still running) is dropped with the note.
                key(note.id) { Paper(note, me, notes, voice) }
            }
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                for (i in dotWindow(ready.notes.size, ready.index)) {
                    Box(Modifier.size(if (i == ready.index) 18.dp else 6.dp, 6.dp).background(if (i == ready.index) c.ink else c.ink.copy(alpha = 0.35f), RoundedCornerShape(3.dp)))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(ICON_BACK, stringResource(Res.string.reader_previous), JarDims.button, onPrevious, enabled = ready.index > 0)
                PrimaryButton(stringResource(if (last) Res.string.reader_back_to_jar else Res.string.reader_next), if (last) onClose else onNext, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RoundIcon(path: String, description: String, size: Dp, onClick: () -> Unit, enabled: Boolean = true) {
    Box(
        Modifier.size(size).alpha(if (enabled) 1f else 0.45f).glass(CircleShape, lift = false)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { PathIcon(path, Theme.colors.ink, 18.dp) }
}

/** The note's paper: it unfolds when it appears (at once under reduced motion) and scrolls inside itself when long. */
@Composable
private fun Paper(note: OpenedNote, me: String, notes: NoteRepository, voice: VoicePlayer) {
    val c = Theme.colors
    val motion = LocalMotion.current
    val unfold = remember { Animatable(if (motion.reduce) 1f else 0f) }
    LaunchedEffect(Unit) { unfold.animateTo(1f, motion.unfold) }
    val shape = RoundedCornerShape(3.dp)
    val from = authorLabel(note, me)
    Column(
        Modifier.fillMaxWidth().graphicsLayer {
            scaleY = 0.25f + 0.75f * unfold.value; alpha = (unfold.value / 0.6f).coerceAtMost(1f)
            rotationZ = -1.5f; transformOrigin = TransformOrigin(0.5f, 0f)
        }
            .shadow(12.dp, shape, ambientColor = c.ink.copy(alpha = 0.2f), spotColor = c.ink.copy(alpha = 0.2f)).background(c.paper, shape)
            .verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 26.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val small = Theme.type.label.copy(letterSpacing = 0.14.em, color = c.inkMuted)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(Res.string.reader_from, from).uppercase(), style = small, modifier = Modifier.weight(1f, fill = false))
            Text(dateText(note.createdAt, full = false).uppercase(), style = small)
        }
        note.body?.takeIf { it.isNotBlank() }?.let { Text(it, style = Theme.type.note.copy(fontSize = 28.sp, lineHeight = 34.sp)) }
        note.photoPath?.let { Photo(it, from, notes) }
        note.voicePath?.let { Voice(it, notes, voice) }
        note.placeName?.takeIf { it.isNotBlank() }?.let { Text(it, style = Theme.type.body.copy(color = c.inkMuted)) }
        note.linkUrl?.takeIf { it.isNotBlank() }?.let { Link(it) }
    }
}

private sealed interface PhotoState {
    data object Loading : PhotoState
    data object Failed : PhotoState
    class Ready(val image: ImageBitmap) : PhotoState
}

/** Downloaded, then decoded off the main thread, and shown whole at the paper's width. */
@Composable
private fun Photo(path: String, from: String, notes: NoteRepository) {
    var tries by remember { mutableIntStateOf(0) }
    val state by produceState<PhotoState>(PhotoState.Loading, path, tries) {
        value = PhotoState.Loading
        value = try {
            val bytes = notes.media("photos", path)
            PhotoState.Ready(withContext(Dispatchers.Default) { bytes.decodeToImageBitmap() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PhotoState.Failed
        } catch (e: OutOfMemoryError) {
            PhotoState.Failed
        }
    }
    when (val s = state) {
        PhotoState.Loading -> Box(Modifier.fillMaxWidth().height(160.dp).background(Theme.colors.ink.copy(alpha = 0.05f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Text(stringResource(Res.string.reader_loading), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
        }
        PhotoState.Failed -> Column { Text(stringResource(Res.string.reader_photo_failed), style = Theme.type.body); TextAction(stringResource(Res.string.retry), { tries++ }) }
        is PhotoState.Ready -> Image(s.image, stringResource(Res.string.reader_photo, from), Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
    }
}

private enum class VoiceUi { Idle, Loading, Playing, Failed }

/** One Play/Stop button. The file is downloaded when Play is tapped; leaving the note, closing the reader or the app going to the background stops it. */
@Composable
private fun Voice(path: String, notes: NoteRepository, voice: VoicePlayer) {
    val c = Theme.colors
    var ui by remember { mutableStateOf(VoiceUi.Idle) }
    val scope = rememberCoroutineScope()
    // The one download-and-start in flight: cancelled before a new one, and when the app goes to the background.
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { voice.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { job?.cancel(); voice.stop(); if (ui != VoiceUi.Failed) ui = VoiceUi.Idle }
    fun play() {
        job?.cancel()
        ui = VoiceUi.Loading
        job = scope.launch {
            ui = try {
                val bytes = notes.media("voice", path)
                ui = VoiceUi.Playing
                if (voice.play(bytes) { ui = VoiceUi.Idle }) ui else VoiceUi.Failed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                VoiceUi.Failed
            }
        }
    }
    if (ui == VoiceUi.Failed) {
        Column { Text(stringResource(Res.string.reader_voice_failed), style = Theme.type.body); TextAction(stringResource(Res.string.retry), ::play) }
    } else {
        Box(
            Modifier.height(JarDims.touch).background(c.ink, CircleShape).clickable(enabled = ui != VoiceUi.Loading, role = Role.Button) {
                if (ui == VoiceUi.Playing) { job?.cancel(); voice.stop(); ui = VoiceUi.Idle } else play()
            }.padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(when (ui) { VoiceUi.Playing -> Res.string.reader_stop; VoiceUi.Loading -> Res.string.reader_loading; else -> Res.string.reader_play }), style = Theme.type.body.copy(color = c.paper, fontWeight = FontWeight.Medium))
        }
    }
}

/** A link opens only if it is a web link, and nothing happens if no app can open it. */
@Composable
private fun Link(url: String) {
    val uri = LocalUriHandler.current
    val c = Theme.colors
    if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
        Box(Modifier.heightIn(min = JarDims.touch).clickable(role = Role.Button) { try { uri.openUri(url) } catch (_: Exception) { } }, contentAlignment = Alignment.CenterStart) {
            Text(url, style = Theme.type.body.copy(color = c.tealText, textDecoration = TextDecoration.Underline), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    } else Text(url, style = Theme.type.body.copy(color = c.inkMuted), maxLines = 2, overflow = TextOverflow.Ellipsis)
}
