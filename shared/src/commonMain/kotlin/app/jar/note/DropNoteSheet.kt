package app.jar.note

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.jar.HomeJar
import app.jar.jar.JarPicture
import app.jar.jar.jarLook
import app.jar.jar.memoriesInside
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.ActionChip
import app.jar.ui.components.Backdrop
import app.jar.ui.components.BottomSheet
import app.jar.ui.components.ICON_BACK
import app.jar.ui.components.ICON_CLOSE
import app.jar.ui.components.ICON_DOWN
import app.jar.ui.components.ICON_MIC
import app.jar.ui.components.ICON_PHOTO
import app.jar.ui.components.ICON_PIN
import app.jar.ui.components.ICON_PLAY
import app.jar.ui.components.ICON_SONG
import app.jar.ui.components.ICON_STOP
import app.jar.ui.components.IconTap
import app.jar.ui.components.JarField
import app.jar.ui.components.PathIcon
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.Print
import app.jar.ui.components.Said
import app.jar.ui.components.SoftButton
import app.jar.ui.components.TextAction
import app.jar.ui.openingDate
import app.jar.ui.text
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.LightColors
import app.jar.ui.theme.RowShape
import app.jar.ui.theme.lifted
import app.jar.ui.theme.paperCard
import app.jar.ui.title
import app.jar.ui.who
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.back
import jar.shared.generated.resources.photo_added
import jar.shared.generated.resources.photo_remove
import jar.shared.generated.resources.place_done
import jar.shared.generated.resources.place_edit
import jar.shared.generated.resources.place_remove
import jar.shared.generated.resources.place_title
import jar.shared.generated.resources.problem_bad_link
import jar.shared.generated.resources.problem_empty
import jar.shared.generated.resources.problem_needs_place
import jar.shared.generated.resources.problem_too_long
import jar.shared.generated.resources.prompt_accent
import jar.shared.generated.resources.prompt_after
import jar.shared.generated.resources.prompt_prefix
import jar.shared.generated.resources.sheet_close
import jar.shared.generated.resources.sheet_connect_to_edit
import jar.shared.generated.resources.sheet_counter
import jar.shared.generated.resources.sheet_leave
import jar.shared.generated.resources.sheet_leave_body
import jar.shared.generated.resources.sheet_leave_stay
import jar.shared.generated.resources.sheet_leave_title
import jar.shared.generated.resources.sheet_link_label
import jar.shared.generated.resources.sheet_map_hint
import jar.shared.generated.resources.sheet_place_label
import jar.shared.generated.resources.sheet_save
import jar.shared.generated.resources.sheet_seal_line
import jar.shared.generated.resources.sheet_seal_private
import jar.shared.generated.resources.sheet_seal_shared
import jar.shared.generated.resources.sheet_submit
import jar.shared.generated.resources.sheet_to
import jar.shared.generated.resources.sheet_tools
import jar.shared.generated.resources.sheet_your_note
import jar.shared.generated.resources.song_remove
import jar.shared.generated.resources.tool_photo
import jar.shared.generated.resources.tool_place
import jar.shared.generated.resources.tool_song
import jar.shared.generated.resources.tool_voice
import jar.shared.generated.resources.voice_hear
import jar.shared.generated.resources.voice_hush
import jar.shared.generated.resources.voice_recording
import jar.shared.generated.resources.voice_remove
import jar.shared.generated.resources.voice_row
import jar.shared.generated.resources.voice_stop
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
private fun DraftProblem.message() = stringResource(
    when (this) {
        DraftProblem.Empty -> Res.string.problem_empty
        DraftProblem.TooLong -> Res.string.problem_too_long
        DraftProblem.BadLink -> Res.string.problem_bad_link
        DraftProblem.NeedsPlace -> Res.string.problem_needs_place
    },
)

/** The jar a memory is going to, as the composer shows it. */
data class Goes(val jarId: String, val title: String, val who: String?, val memories: Int)

/**
 * Adding a memory, or changing one: words on paper, and a photo, a voice, a song and a place beside them, all in any jar.
 * When [editing], an [offline] phone cannot save. [onClose] gets true once it was saved and the seal has played.
 */
@Composable
fun DropNoteSheet(
    editor: NoteEditor, media: NoteMedia, goes: Goes,
    offline: Boolean = false, editing: Boolean = false, onClose: (sent: Boolean) -> Unit,
    /** The jars it can go to instead; with none but its own the jar is only named. */
    jars: List<HomeJar> = emptyList(), now: Instant = Clock.System.now(), onMove: (HomeJar) -> Unit = {},
    /** Hooks the system Back button: enabled while something is open over the page, to close it. */
    backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
) {
    val state by editor.state.collectAsStateWithLifecycle()
    val d = state.draft
    val scope = rememberCoroutineScope()
    var sealing by remember { mutableStateOf(false) }
    var singing by remember { mutableStateOf(d.linkUrl != null) }
    var placing by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val blocked = editing && offline
    val photo = media.photo(d.photoFile, editor::attachPhoto)
    val voice = media.voice(d.voiceFile, editor::attachVoice)
    val focus = LocalFocusManager.current
    val unkept = !state.saving && !sealing && (editor.unkept || voice.seconds != null)
    /** Nothing written is thrown away without asking. */
    fun close() { if (unkept) { focus.clearFocus(); leaving = true } else onClose(false) }
    backHandler(unkept) { close() }
    backHandler(choosing) { choosing = false }
    backHandler(leaving) { leaving = false }
    val songFocus = remember { FocusRequester() }
    // Only when it was just asked for, not for one that was there.
    var ask by remember { mutableStateOf(false) }
    LaunchedEffect(ask) { if (ask) { songFocus.requestFocus(); ask = false } }

    Box(Modifier.fillMaxSize()) {
        Backdrop {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().semantics { if (placing || choosing || leaving) hideFromAccessibility() }) {
                Row(Modifier.fillMaxWidth().padding(horizontal = JarDims.tight).padding(top = JarDims.tight), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconTap(ICON_CLOSE, stringResource(Res.string.sheet_close), ::close)
                    GoesTo(goes, if (jars.size > 1 && !editing) ({ focus.clearFocus(); choosing = true }) else null)
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = JarDims.listPad, vertical = JarDims.tight),
                    verticalArrangement = Arrangement.spacedBy(JarDims.gap),
                ) {
                    AccentHeading(stringResource(Res.string.prompt_prefix), stringResource(Res.string.prompt_accent), after = stringResource(Res.string.prompt_after), size = 32.sp)
                    LinedPaper(d.body, editor::setBody)
                    if (d.photoFile != null) PhotoCard(photo) { editor.attachPhoto(null) }
                    if (singing) SongRow(d.linkUrl.orEmpty(), editor::setLink, songFocus) { editor.setLink(null); singing = false }
                    if (voice.seconds != null) AddedRow(ICON_MIC, stringResource(Res.string.voice_recording, clock(voice.seconds))) { ActionChip(stringResource(Res.string.voice_stop), voice.record, filled = true) }
                    else if (d.voiceFile != null) AddedRow(ICON_MIC, stringResource(Res.string.voice_row)) {
                        voice.hear?.let { IconTap(if (voice.playing) ICON_STOP else ICON_PLAY, stringResource(if (voice.playing) Res.string.voice_hush else Res.string.voice_hear), it) }
                        IconTap(ICON_CLOSE, stringResource(Res.string.voice_remove), { if (voice.playing) voice.hear?.invoke(); editor.attachVoice(null) }, size = 16.dp)
                    }
                    if (d.placeName != null || d.lat != null) AddedRow(ICON_PIN, d.placeName.orEmpty(), stringResource(Res.string.place_edit), { placing = true }) {
                        IconTap(ICON_CLOSE, stringResource(Res.string.place_remove), { editor.setPlace(null, null, null) }, size = 16.dp)
                    }
                    Text(
                        listOfNotNull(
                            stringResource(Res.string.sheet_seal_line, openingDate()),
                            stringResource(if (state.signed) Res.string.sheet_seal_shared else Res.string.sheet_seal_private),
                        ).joinToString(" "),
                        style = Jar.type.small.copy(color = Jar.colors.inkMuted),
                    )
                }
                // Beside the button, so why nothing happened is seen wherever the page is scrolled.
                val trouble = state.problem?.message() ?: state.error?.text() ?: (if (blocked) stringResource(Res.string.sheet_connect_to_edit) else null) ?: photo.problem ?: voice.problem
                Column(Modifier.padding(horizontal = JarDims.listPad).padding(top = JarDims.tight, bottom = JarDims.gap), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    trouble?.let { Said(it) }
                    val tools = stringResource(Res.string.sheet_tools)
                    Row(Modifier.fillMaxWidth().paperCard().semantics { contentDescription = tools }) {
                        Tool(ICON_PHOTO, Res.string.tool_photo, true) { focus.clearFocus(); photo.pick() }
                        // One at a time: the one there is taken away before another is made.
                        Tool(ICON_MIC, Res.string.tool_voice, d.voiceFile == null) { focus.clearFocus(); voice.record() }
                        Tool(ICON_SONG, Res.string.tool_song, !singing) { singing = true; ask = true }
                        Tool(ICON_PIN, Res.string.tool_place, true) { focus.clearFocus(); placing = true }
                    }
                    PrimaryButton(
                        stringResource(if (editing) Res.string.sheet_save else Res.string.sheet_submit),
                        { scope.launch { if (editor.submit()) { if (editing) onClose(true) else sealing = true } } },
                        enabled = !state.saving && !sealing && !blocked && voice.seconds == null,
                    )
                }
            }
            if (choosing) JarChoice(jars, goes.jarId, now, { onMove(it); choosing = false }) { choosing = false }
            if (leaving) BottomSheet({ leaving = false }) {
                Text(stringResource(Res.string.sheet_leave_title), Modifier.semantics { heading() }, style = Jar.type.title)
                Text(stringResource(Res.string.sheet_leave_body), style = Jar.type.body)
                SoftButton(stringResource(Res.string.sheet_leave), { onClose(false) })
                TextAction(stringResource(Res.string.sheet_leave_stay), { leaving = false }, Modifier.align(Alignment.CenterHorizontally))
            }
        }
        if (placing) PlacePage(d, media, backHandler, { placing = false }) { name, lat, lng -> editor.setPlace(name, lat, lng); placing = false }
        if (sealing) SealAnimation({ onClose(true) })
    }
}

private fun clock(seconds: Int) = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/** Which jar it goes to and who will read it, so nobody puts something private in the wrong one. [onPick] null: it stays there. */
@Composable
private fun RowScope.GoesTo(goes: Goes, onPick: (() -> Unit)?) {
    val label = stringResource(Res.string.sheet_to)
    Row(
        Modifier.weight(1f, fill = false).heightIn(min = JarDims.touch).clip(RowShape).let { if (onPick != null) it.clickable(onClickLabel = label, role = Role.Button, onClick = onPick) else it }
            .semantics(mergeDescendants = true) {}.padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        JarPicture(goes.memories, jarLook(goes.jarId), "", Modifier.width(26.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(goes.title, style = Jar.type.body.copy(fontWeight = FontWeight.Medium, lineHeight = 19.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            goes.who?.let { Text(it, style = Jar.type.small.copy(fontSize = 13.sp, lineHeight = 16.sp, color = Jar.colors.inkMuted), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (onPick != null) PathIcon(ICON_DOWN, Jar.colors.ink, 16.dp)
    }
}

@Composable
private fun BoxScope.JarChoice(jars: List<HomeJar>, at: String, now: Instant, onPick: (HomeJar) -> Unit, onClose: () -> Unit) = BottomSheet(onClose) {
    Text(stringResource(Res.string.sheet_to), Modifier.semantics { heading() }, style = Jar.type.title)
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        jars.forEach { j ->
            val on = j.id == at
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RowShape).selectable(on, role = Role.RadioButton) { onPick(j) }
                    .let { if (on) it.background(Jar.colors.accent.copy(alpha = 0.14f)) else it }.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                JarPicture(j.memoriesInside(now), jarLook(j.id), "", Modifier.width(38.dp))
                Column(Modifier.weight(1f)) {
                    Text(j.title(), style = Jar.type.body.copy(fontWeight = FontWeight.SemiBold))
                    j.who()?.let { Text(it, style = Jar.type.small.copy(color = Jar.colors.inkMuted)) }
                }
            }
        }
    }
}

/** The words as handwriting on ruled paper, tilted a little. The count shows only when the room runs out. */
@Composable
private fun LinedPaper(value: String, onChange: (String) -> Unit) {
    val c = Jar.colors
    val label = stringResource(Res.string.sheet_your_note)
    val shape = RoundedCornerShape(6.dp)
    val start = with(LocalDensity.current) { Jar.type.note.lineHeight.toPx() }
    // As the writing itself is set: large text does not grow every size by the same amount.
    var rule by remember { mutableFloatStateOf(start) }
    Column(Modifier.fillMaxWidth().rotate(-0.7f).lifted(shape).background(c.paper, shape).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp)) {
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = Jar.type.note,
            onTextLayout = { if (it.lineCount > 1) rule = it.getLineBaseline(1) - it.getLineBaseline(0) },
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().heightIn(min = 172.dp).semantics { contentDescription = label }
                .drawBehind {
                    var y = rule
                    while (y < size.height + 1) { drawLine(c.clay.copy(alpha = 0.28f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); y += rule }
                },
        )
        val count = value.charCount()
        if (count > MAX_BODY - 500) Text(
            stringResource(Res.string.sheet_counter, count, MAX_BODY), Modifier.fillMaxWidth(),
            style = Jar.type.small.copy(color = c.inkMuted, fontFeatureSettings = "tnum"), textAlign = TextAlign.End,
        )
    }
}

/** The photo as a small print, with its way out. */
@Composable
private fun PhotoCard(photo: PhotoPick, onRemove: () -> Unit) = Row(verticalAlignment = Alignment.Top) {
    val added = stringResource(Res.string.photo_added)
    Print(Modifier.padding(vertical = 4.dp).rotate(-3f)) {
        if (photo.preview != null) Image(photo.preview, added, Modifier.size(112.dp, 104.dp), contentScale = ContentScale.Crop)
        else Box(Modifier.size(112.dp, 104.dp).background(Jar.colors.clay.copy(alpha = 0.18f)).semantics { contentDescription = added }, contentAlignment = Alignment.Center) { PathIcon(ICON_PHOTO, LightColors.inkMuted, 30.dp) }
    }
    IconTap(ICON_CLOSE, stringResource(Res.string.photo_remove), onRemove, size = 16.dp)
}

/** One thing added, on one thin line. */
@Composable
private fun AddedRow(icon: String, text: String, clickLabel: String? = null, onClick: (() -> Unit)? = null, controls: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = JarDims.touch).paperCard(LineShape).let { if (onClick != null) it.clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick) else it }.padding(start = 14.dp, end = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    PathIcon(icon, Jar.colors.ink, 18.dp)
    Text(text, Modifier.weight(1f), style = Jar.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
    controls()
}

@Composable
private fun SongRow(value: String, onChange: (String) -> Unit, focus: FocusRequester, onRemove: () -> Unit) {
    val label = stringResource(Res.string.sheet_link_label)
    Row(Modifier.fillMaxWidth().heightIn(min = JarDims.touch).paperCard(LineShape).padding(start = 14.dp, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PathIcon(ICON_SONG, Jar.colors.ink, 18.dp)
        BasicTextField(
            // What a song app copies can have words around the link.
            value, { v -> onChange(if (v.any(Char::isWhitespace)) LINK.find(v)?.value ?: v.trim() else v) }, Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = label }, singleLine = true, textStyle = Jar.type.body, cursorBrush = SolidColor(Jar.colors.accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            decorationBox = { inner ->
                Box(Modifier.heightIn(min = JarDims.touch), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(label, Modifier.clearAndSetSemantics { }, style = Jar.type.body.copy(color = Jar.colors.inkMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            },
        )
        IconTap(ICON_CLOSE, stringResource(Res.string.song_remove), onRemove, size = 16.dp)
    }
}

private val LINK = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
private val LineShape = RoundedCornerShape(16.dp)

@Composable
private fun RowScope.Tool(icon: String, title: StringResource, enabled: Boolean, onClick: () -> Unit) {
    val color = if (enabled) Jar.colors.ink else Jar.colors.inkMuted
    Column(
        Modifier.weight(1f).heightIn(min = 58.dp).alpha(if (enabled) 1f else 0.55f).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        PathIcon(icon, color, 23.dp)
        Text(stringResource(title), style = Jar.type.small.copy(fontWeight = FontWeight.Medium, color = color), maxLines = 1)
    }
}

/** A map with a pin and the place's name, over the page. Nothing is kept until it is whole and added; closing it leaves the place as it was. */
@Composable
private fun PlacePage(d: NoteDraft, media: NoteMedia, backHandler: @Composable (Boolean, () -> Unit) -> Unit, onClose: () -> Unit, onDone: (String, Double, Double) -> Unit) {
    backHandler(true, onClose)
    var name by remember { mutableStateOf(d.placeName.orEmpty()) }
    var at by remember { mutableStateOf(if (d.lat != null && d.lng != null) d.lat to d.lng else null) }
    var missing by remember { mutableStateOf(false) }
    // Swallow touches so nothing reaches the memory underneath.
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) { Backdrop {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(JarDims.tight), verticalAlignment = Alignment.CenterVertically) {
                IconTap(ICON_BACK, stringResource(Res.string.back), onClose)
                Text(stringResource(Res.string.place_title), Modifier.weight(1f).semantics { heading() }, style = Jar.type.display.copy(fontSize = 28.sp, lineHeight = 31.sp))
            }
            media.place(at?.first, at?.second, { la, ln -> at = la to ln; missing = false }, Modifier.fillMaxWidth().weight(1f))
            Column(Modifier.padding(JarDims.listPad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.sheet_map_hint), style = Jar.type.small.copy(color = Jar.colors.inkMuted))
                JarField(name, { name = it.take(200); missing = false }, stringResource(Res.string.sheet_place_label), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done))
                if (missing) Said(stringResource(Res.string.problem_needs_place))
                val spot = at
                PrimaryButton(stringResource(Res.string.place_done), { if (spot != null && name.isNotBlank()) onDone(name.trim(), spot.first, spot.second) else missing = true }, dim = spot == null || name.isBlank())
            }
        }
    } }
}
