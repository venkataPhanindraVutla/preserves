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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.jar.note.NoteRepository
import app.jar.note.OpenedNote
import app.jar.note.VoicePlayer
import app.jar.ui.components.ActionChip
import app.jar.ui.components.Backdrop
import app.jar.ui.components.Face
import app.jar.ui.components.ICON_BACK
import app.jar.ui.components.ICON_CLOSE
import app.jar.ui.components.ICON_NEXT
import app.jar.ui.components.ICON_PIN
import app.jar.ui.components.ICON_SHUFFLE
import app.jar.ui.components.ICON_SONG
import app.jar.ui.components.IconTap
import app.jar.ui.components.PathIcon
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.Print
import app.jar.ui.components.TextAction
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.LightColors
import app.jar.ui.theme.LocalMotion
import app.jar.ui.theme.RowShape
import app.jar.ui.theme.lifted
import app.jar.ui.theme.paperCard
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.cassette
import jar.shared.generated.resources.reader_back_to_jar
import jar.shared.generated.resources.reader_by
import jar.shared.generated.resources.reader_by_you
import jar.shared.generated.resources.reader_close
import jar.shared.generated.resources.reader_link
import jar.shared.generated.resources.reader_loading
import jar.shared.generated.resources.reader_next
import jar.shared.generated.resources.reader_photo
import jar.shared.generated.resources.reader_photo_failed
import jar.shared.generated.resources.reader_play
import jar.shared.generated.resources.reader_position
import jar.shared.generated.resources.reader_previous
import jar.shared.generated.resources.reader_shuffle
import jar.shared.generated.resources.reader_song
import jar.shared.generated.resources.reader_stop
import jar.shared.generated.resources.reader_voice_failed
import jar.shared.generated.resources.retry
import jar.shared.generated.resources.tape
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** One opened memory at a time, as a page of a scrapbook. Close, system Back and the last one's button all go to [onClose]. */
@Composable
internal fun Reader(
    ready: OpenedState.Ready, title: String, me: String, notes: NoteRepository, voice: VoicePlayer,
    onClose: () -> Unit, onShuffle: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
) {
    val c = Theme.colors
    val note = ready.notes[ready.index]
    val last = ready.index == ready.notes.lastIndex
    Backdrop {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = JarDims.listPad).padding(top = JarDims.tight, bottom = JarDims.gap), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconTap(ICON_CLOSE, stringResource(Res.string.reader_close), onClose, Modifier.offset(x = (-12).dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, Modifier.semantics { heading() }, style = Theme.type.body.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(Res.string.reader_position, ready.index + 1, ready.notes.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = Theme.type.small.copy(color = c.inkMuted, fontFeatureSettings = "tnum"),
                    )
                }
                IconTap(ICON_SHUFFLE, stringResource(Res.string.reader_shuffle), onShuffle, Modifier.offset(x = 12.dp))
            }
            // A new key per memory: its photo and voice state (and any download still running) is dropped with it.
            Box(Modifier.weight(1f).fillMaxWidth()) { key(note.id) { Page(note, authorLabel(note, me), notes, voice) } }
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                Face(note.authorAvatar.orEmpty(), note.authorName.orEmpty(), size = 44.dp)
                Text(
                    if (note.authorId == me) stringResource(Res.string.reader_by_you) else stringResource(Res.string.reader_by, authorLabel(note, me)),
                    Modifier.weight(1f), style = Theme.type.body.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium),
                )
                Text(dateText(note.createdAt), style = Theme.type.small.copy(color = c.inkMuted))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTap(ICON_BACK, stringResource(Res.string.reader_previous), onPrevious, Modifier.size(JarDims.button).paperCard(CircleShape), enabled = ready.index > 0)
                PrimaryButton(stringResource(if (last) Res.string.reader_back_to_jar else Res.string.reader_next), if (last) onClose else onNext, Modifier.weight(1f))
            }
        }
    }
}

/** The page: it unfolds when it appears (at once under reduced motion) and scrolls when it is long. */
@Composable
private fun Page(note: OpenedNote, from: String, notes: NoteRepository, voice: VoicePlayer) {
    val c = Theme.colors
    val motion = LocalMotion.current
    val unfold = remember { Animatable(if (motion.reduce) 1f else 0f) }
    LaunchedEffect(Unit) { unfold.animateTo(1f, motion.unfold) }
    val shape = RoundedCornerShape(6.dp)
    val place = note.placeName?.takeIf { it.isNotBlank() }
    Column(
        Modifier.fillMaxSize().graphicsLayer { scaleY = 0.25f + 0.75f * unfold.value; alpha = (unfold.value / 0.6f).coerceAtMost(1f); transformOrigin = TransformOrigin(0.5f, 0f) }
            .verticalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 12.dp),
    ) {
        Column(Modifier.fillMaxWidth().lifted(shape).background(c.paper, shape).padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            note.photoPath?.let { path ->
                Box(Modifier.fillMaxWidth(0.88f)) {
                    Print(Modifier.rotate(-2f), place) { Photo(path, from, notes) }
                    Image(painterResource(Res.drawable.tape), null, Modifier.align(Alignment.TopCenter).offset(y = (-12).dp).width(76.dp).rotate(-4f))
                }
            }
            note.body?.takeIf { it.isNotBlank() }?.let { Text(it, style = Theme.type.note.copy(fontSize = 27.sp, lineHeight = 33.sp)) }
            if (place != null && note.photoPath == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PathIcon(ICON_PIN, c.inkMuted, 19.dp)
                Text(place, style = Theme.type.body.copy(color = c.inkMuted))
            }
            note.voicePath?.let { Voice(it, notes, voice) }
            note.linkUrl?.takeIf { it.isNotBlank() }?.let { Link(it) }
        }
    }
}

private sealed interface PhotoState {
    data object Loading : PhotoState
    data object Failed : PhotoState
    class Ready(val image: ImageBitmap) : PhotoState
}

/** Downloaded, then decoded off the main thread, and shown whole at the print's width. */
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
        PhotoState.Loading -> Box(Modifier.fillMaxWidth().height(160.dp).background(LightColors.clay.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Text(stringResource(Res.string.reader_loading), style = Theme.type.small.copy(color = LightColors.inkMuted))
        }
        // The print is white in the evening too, so its words keep their daytime colour.
        PhotoState.Failed -> Column(Modifier.fillMaxWidth().heightIn(min = 120.dp).background(LightColors.clay.copy(alpha = 0.18f)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(Res.string.reader_photo_failed), style = Theme.type.body.copy(color = LightColors.ink))
            ActionChip(stringResource(Res.string.retry), { tries++ })
        }
        is PhotoState.Ready -> Image(s.image, stringResource(Res.string.reader_photo, from), Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
    }
}

private enum class VoiceUi { Idle, Loading, Playing, Failed }

/** A cassette that plays and stops. The file is downloaded when Play is tapped; leaving the note, closing the reader or the app going to the background stops it. */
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
        Row(
            Modifier.clip(RowShape).clickable(enabled = ui != VoiceUi.Loading, role = Role.Button) {
                if (ui == VoiceUi.Playing) { job?.cancel(); voice.stop(); ui = VoiceUi.Idle } else play()
            },
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(Res.drawable.cassette), null, Modifier.width(94.dp))
            Text(
                stringResource(when (ui) { VoiceUi.Playing -> Res.string.reader_stop; VoiceUi.Loading -> Res.string.reader_loading; else -> Res.string.reader_play }),
                Modifier.padding(end = 12.dp), style = Theme.type.body.copy(fontWeight = FontWeight.Medium, color = c.accent),
            )
        }
    }
}

/** A link opens only if it is a web link, and nothing happens if no app can open it. One from a song app says so. */
@Composable
private fun Link(url: String) {
    val uri = LocalUriHandler.current
    val c = Theme.colors
    if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) return Text(url, style = Theme.type.body.copy(color = c.inkMuted), maxLines = 2, overflow = TextOverflow.Ellipsis)
    val host = url.substringAfter("://").substringBefore('/').substringBefore('?').lowercase().removePrefix("www.")
    val song = SONGS.any { host == it || host.endsWith(".$it") }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(c.clay.copy(alpha = 0.22f)).clickable(role = Role.Button) { try { uri.openUri(url) } catch (_: Exception) { } }.padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PathIcon(if (song) ICON_SONG else ICON_NEXT, c.ink, 18.dp)
        Column(Modifier.weight(1f)) {
            Text(stringResource(if (song) Res.string.reader_song else Res.string.reader_link), style = Theme.type.body.copy(fontWeight = FontWeight.Medium))
            // Where it goes, before it is tapped.
            Text(host, style = Theme.type.small.copy(color = c.inkMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val SONGS = listOf("spotify.com", "spotify.link", "music.apple.com", "youtube.com", "youtu.be", "soundcloud.com", "jiosaavn.com", "gaana.com", "wynk.in", "music.amazon.in", "music.amazon.com")
