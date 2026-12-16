package app.jar.note

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.jar.PromptHeading
import app.jar.seal.Openings
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CornerSun
import app.jar.ui.components.GlassButton
import app.jar.ui.components.JarField
import app.jar.ui.components.KindBadge
import app.jar.ui.components.PrimaryButton
import app.jar.ui.openingDate
import app.jar.ui.openingDay
import app.jar.ui.text
import app.jar.ui.theme.Jar
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.glass
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.problem_bad_link
import jar.shared.generated.resources.problem_empty
import jar.shared.generated.resources.problem_needs_place
import jar.shared.generated.resources.problem_not_allowed
import jar.shared.generated.resources.problem_too_long
import jar.shared.generated.resources.sheet_add_line
import jar.shared.generated.resources.sheet_close
import jar.shared.generated.resources.sheet_connect_to_edit
import jar.shared.generated.resources.sheet_counter
import jar.shared.generated.resources.sheet_link_hint
import jar.shared.generated.resources.sheet_link_label
import jar.shared.generated.resources.sheet_map_hint
import jar.shared.generated.resources.sheet_place_label
import jar.shared.generated.resources.sheet_places_footer
import jar.shared.generated.resources.sheet_save
import jar.shared.generated.resources.sheet_seal_line
import jar.shared.generated.resources.sheet_signed
import jar.shared.generated.resources.sheet_songs_footer
import jar.shared.generated.resources.sheet_submit
import jar.shared.generated.resources.sheet_submit_place
import jar.shared.generated.resources.sheet_why_label
import jar.shared.generated.resources.sheet_your_note
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

@Composable
private fun DraftProblem.message() = stringResource(
    when (this) {
        DraftProblem.Empty -> Res.string.problem_empty
        DraftProblem.TooLong -> Res.string.problem_too_long
        DraftProblem.BadLink -> Res.string.problem_bad_link
        DraftProblem.NeedsPlace -> Res.string.problem_needs_place
        DraftProblem.NotAllowed -> Res.string.problem_not_allowed
    },
)

/**
 * The writing sheet for one kind: its prompt, the note on lined paper, and only the attachments that kind allows (the
 * platform draws them through [media]). [now] names the opening in the seal line. When [editing], an [offline] phone
 * cannot save. [onClose] gets true once the note was saved and the seal has played.
 */
@Composable
fun DropNoteSheet(
    editor: NoteEditor, media: NoteMedia, now: Instant,
    offline: Boolean = false, editing: Boolean = false, onClose: (sent: Boolean) -> Unit,
    /** The jar is for two: its prompt speaks of the other one. */
    friend: Boolean = false,
) {
    val state by editor.state.collectAsStateWithLifecycle()
    val kind = state.draft.kind
    val d = state.draft
    val scope = rememberCoroutineScope()
    var sealing by remember { mutableStateOf(false) }
    var line by remember { mutableStateOf(d.body.isNotEmpty()) }
    val blocked = editing && offline
    val opening = maxOf(now, Openings.start)

    Box(Modifier.fillMaxSize()) {
        val scroll = rememberScrollState()
        Backdrop({ CornerSun(scroll) }) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                if (kind.allowsPlace) {
                    Box(Modifier.fillMaxWidth().height(280.dp)) {
                        media.place(d.lat, d.lng, { la, ln -> editor.setPlace(d.placeName, la, ln) }, Modifier.fillMaxSize())
                        Header(kind, { onClose(false) }, Modifier.padding(JarDims.screenPad))
                        Text(stringResource(Res.string.sheet_map_hint), Modifier.align(Alignment.BottomStart).padding(JarDims.screenPad), style = Jar.type.body)
                    }
                } else Header(kind, { onClose(false) }, Modifier.padding(horizontal = JarDims.screenPad, vertical = JarDims.tight))

                Column(
                    Modifier.weight(1f).let { if (kind.allowsPlace) it.glass(PaneShape) else it }.verticalScroll(scroll).padding(JarDims.screenPad),
                    verticalArrangement = Arrangement.spacedBy(JarDims.gap),
                ) {
                    PromptHeading(kind, Modifier.padding(end = 40.dp), friend)
                    if (kind.allowsLink) {
                        Column(Modifier.fillMaxWidth().glass(PaneShape).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                            JarField(d.linkUrl.orEmpty(), editor::setLink, stringResource(Res.string.sheet_link_label), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                            Text(stringResource(Res.string.sheet_link_hint), style = Jar.type.small)
                        }
                    }
                    if (kind.allowsPlace) {
                        JarField(d.placeName.orEmpty(), { editor.setPlace(it.ifBlank { null }, d.lat, d.lng) }, stringResource(Res.string.sheet_place_label))
                    }
                    if (kind.allowsPlace && !line) {
                        GlassButton(stringResource(Res.string.sheet_add_line), { line = true })
                    } else {
                        if (kind.allowsLink) Text(stringResource(Res.string.sheet_why_label).uppercase(), style = Jar.type.label)
                        LinedPaper(d.body, editor::setBody, kind.maxBody)
                    }
                    run {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                            if (kind.allowsPhoto) media.photo(d.photoFile, editor::attachPhoto, Modifier.weight(1f))
                            media.voice(d.voiceFile, editor::attachVoice, Modifier.weight(1f))
                        }
                    }
                    when (kind) {
                        JarKind.Songs -> Text(stringResource(Res.string.sheet_songs_footer, openingDay(opening)), style = Jar.type.small)
                        JarKind.Places -> Text(stringResource(Res.string.sheet_places_footer, openingDay(opening)), style = Jar.type.small)
                        else -> Unit
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(JarDims.tight), verticalAlignment = Alignment.Top) {
                        Lock(Modifier.padding(top = 3.dp))
                        Text(stringResource(Res.string.sheet_seal_line, openingDate(opening)), style = Jar.type.small)
                    }
                    if (state.signed) Text(stringResource(Res.string.sheet_signed), style = Jar.type.small)
                    // Both are announced when they appear, so a screen reader hears why nothing happened.
                    state.problem?.let { Text(it.message(), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Jar.type.body) }
                    state.error?.let { Text(it.text(), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Jar.type.body) }
                    if (blocked) Text(stringResource(Res.string.sheet_connect_to_edit), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Jar.type.body)
                }
                PrimaryButton(
                    stringResource(if (editing) Res.string.sheet_save else if (kind.allowsPlace) Res.string.sheet_submit_place else Res.string.sheet_submit),
                    {
                        scope.launch {
                            if (editor.submit()) { if (editing) onClose(true) else sealing = true }
                        }
                    },
                    Modifier.padding(horizontal = JarDims.screenPad).padding(bottom = JarDims.screenPad),
                    enabled = !state.saving && !sealing && !blocked,
                )
            }
        }
        if (sealing) SealAnimation({ onClose(true) })
    }
}

@Composable
private fun Header(kind: JarKind, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val close = stringResource(Res.string.sheet_close)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(JarDims.tight)) {
        Box(
            Modifier.size(JarDims.touch).glass(CircleShape, lift = false).clickable(role = Role.Button, onClick = onClose).semantics { contentDescription = close },
            contentAlignment = Alignment.Center,
        ) {
            val ink = Jar.colors.ink
            Canvas(Modifier.size(16.dp)) {
                val w = 2.dp.toPx()
                drawLine(ink, Offset(0f, 0f), Offset(size.width, size.height), w, StrokeCap.Round)
                drawLine(ink, Offset(size.width, 0f), Offset(0f, size.height), w, StrokeCap.Round)
            }
        }
        KindBadge(kind)
    }
}

/** The note as handwriting on ruled paper, tilted a little, with its character count. */
@Composable
private fun LinedPaper(value: String, onChange: (String) -> Unit, max: Int) {
    val c = Jar.colors
    val label = stringResource(Res.string.sheet_your_note)
    val shape = RoundedCornerShape(4.dp)
    val rule = with(LocalDensity.current) { Jar.type.note.lineHeight.toPx() }
    Column(
        Modifier.fillMaxWidth().rotate(-1.2f).shadow(4.dp, shape, ambientColor = c.ink.copy(alpha = 0.2f), spotColor = c.ink.copy(alpha = 0.2f))
            .background(c.paper, shape).padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 14.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = Jar.type.note,
            cursorBrush = SolidColor(c.ink),
            modifier = Modifier.fillMaxWidth().heightIn(min = 224.dp).semantics { contentDescription = label }
                .drawBehind {
                    var y = rule
                    while (y < size.height) { drawLine(c.teal.copy(alpha = 0.16f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); y += rule }
                },
        )
        Text(
            stringResource(Res.string.sheet_counter, value.charCount(), max), Modifier.fillMaxWidth(),
            style = Jar.type.small.copy(color = c.inkMuted, fontFeatureSettings = "tnum"), textAlign = TextAlign.End,
        )
    }
}

/** A small padlock beside the seal line. Decorative. */
@Composable
private fun Lock(modifier: Modifier = Modifier) {
    val ink = Jar.colors.ink
    Canvas(modifier.size(14.dp)) {
        val w = 1.6.dp.toPx()
        drawRoundRect(ink, Offset(size.width * .2f, size.height * .45f), Size(size.width * .6f, size.height * .45f), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), Stroke(w))
        drawArc(ink, 180f, 180f, false, Offset(size.width * .3f, size.height * .1f), Size(size.width * .4f, size.height * .7f), style = Stroke(w, cap = StrokeCap.Round))
    }
}
