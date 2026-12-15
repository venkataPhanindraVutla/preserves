package app.jar.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.account.Msg
import app.jar.circle.Circle
import app.jar.circle.CirclesModel
import app.jar.circle.CirclesState
import app.jar.jar.circleShareText
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.GlassButton
import app.jar.ui.components.JarField
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.TextAction
import app.jar.ui.text
import app.jar.ui.theme.CardShape
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.LocalHazeState
import app.jar.ui.theme.PillShape
import app.jar.ui.theme.glass
import jar.shared.generated.resources.*
import kotlin.time.Clock
import kotlin.time.Instant
import org.jetbrains.compose.resources.stringResource

/**
 * Your circles, as a sheet over Home. [prefillCode] non-null opens the join field (empty for "Have an invite code?",
 * the code from a circle link otherwise): nothing joins until the user taps Join. [jarCounts] maps a circle id to its jars.
 */
@Composable
fun CirclesSheet(
    model: CirclesModel,
    me: String,
    jarCounts: Map<String, Int>,
    prefillCode: String?,
    onShare: (String) -> Unit,
    onPeople: (Circle) -> Unit,
    onTryDuoCode: (String) -> Unit,
    onClose: () -> Unit,
    myName: String = "",
    now: Instant = Clock.System.now(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    CirclesSheetContent(
        state, me, jarCounts, prefillCode, model::create, model::join, model::rename, model::newCode, model::delete, model::leave,
        onShare, onPeople, onTryDuoCode, onClose, myName, now,
    )
}

private enum class Mode { None, Start, Join }
private enum class Ask { Rename, Leave, Delete, NewCode }

@Composable
fun CirclesSheetContent(
    state: CirclesState,
    me: String,
    jarCounts: Map<String, Int>,
    prefillCode: String?,
    onCreate: (String) -> Unit,
    onJoin: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onNewCode: (String) -> Unit,
    onDelete: (String) -> Unit,
    onLeave: (String) -> Unit,
    onShare: (String) -> Unit,
    onPeople: (Circle) -> Unit,
    onTryDuoCode: (String) -> Unit,
    onClose: () -> Unit,
    myName: String = "",
    now: Instant = Clock.System.now(),
) {
    var mode by remember(prefillCode) { mutableStateOf(if (prefillCode != null) Mode.Join else Mode.None) }
    var code by remember(prefillCode) { mutableStateOf(prefillCode.orEmpty()) }
    var name by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf<Pair<String, Ask>?>(null) }
    var newName by remember { mutableStateOf("") }
    val c = Theme.colors
    val idle = !state.offline && !state.joining
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(c.ink.copy(alpha = 0.38f)).pointerInput(Unit) { detectTapGestures { onClose() } })
        // The panel is solid ground: no blur from the Home backdrop shows through it.
        CompositionLocalProvider(LocalHazeState provides null) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxSize().padding(top = 96.dp).background(c.ground, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 5.dp).background(c.ink.copy(alpha = 0.25f), RoundedCornerShape(3.dp)))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AccentHeading(stringResource(Res.string.sheet_circles_prefix), stringResource(Res.string.sheet_circles_accent), Modifier.weight(1f))
                    val close = stringResource(Res.string.sheet_circles_close)
                    TextAction("×", onClose, Modifier.semantics { contentDescription = close })
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.offline) Text(stringResource(Res.string.offline_last_seen), style = Theme.type.small.copy(color = c.inkMuted))
                    if (state.circles.isEmpty()) Text(stringResource(Res.string.sheet_circles_empty), style = Theme.type.body.copy(color = c.inkMuted))
                    state.circles.forEach { circle ->
                        CircleCard(
                            circle, circle.createdBy == me, jarCounts[circle.id] ?: 0, idle, state.hasNotes == circle.id,
                            asking?.takeIf { it.first == circle.id }?.second, newName,
                            onAsk = { a -> asking = circle.id to a; if (a == Ask.Rename) newName = circle.name },
                            onNewName = { newName = it },
                            onCancel = { asking = null },
                            onRename = { onRename(circle.id, newName); asking = null },
                            onNewCode = { onNewCode(circle.id); asking = null },
                            onDelete = { onDelete(circle.id); asking = null },
                            onLeave = { onLeave(circle.id); asking = null },
                            onShare = onShare, onPeople = { onPeople(circle) }, myName = myName, now = now,
                        )
                    }
                    when (mode) {
                        Mode.Start -> Column(verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                            JarField(name, { name = it }, stringResource(Res.string.circles_name_label))
                            GlassButton(stringResource(Res.string.circles_start), { onCreate(name); name = ""; mode = Mode.None }, enabled = name.isNotBlank() && idle)
                        }
                        Mode.Join -> Column(verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                            JarField(code, { code = it }, stringResource(Res.string.circles_code_label))
                            GlassButton(stringResource(Res.string.circles_join), { onJoin(code) }, enabled = code.isNotBlank() && idle)
                        }
                        Mode.None -> Unit
                    }
                    state.error?.let {
                        Text(it.text(), style = Theme.type.body)
                        if (it.msg == Msg.NO_CIRCLE_WITH_CODE && code.isNotBlank()) TextAction(stringResource(Res.string.circles_try_duo), { onTryDuoCode(code) })
                    }
                }
                PrimaryButton(stringResource(Res.string.sheet_start), { mode = Mode.Start }, Modifier.height(56.dp), enabled = idle)
                GlassButton(stringResource(Res.string.sheet_join), { mode = Mode.Join }, Modifier.height(JarDims.touch), enabled = idle)
            }
        }
    }
}

@Composable
private fun CircleCard(
    circle: Circle, maker: Boolean, jars: Int, enabled: Boolean, hasNotes: Boolean, asking: Ask?, newName: String,
    onAsk: (Ask) -> Unit, onNewName: (String) -> Unit, onCancel: () -> Unit, onRename: () -> Unit, onNewCode: () -> Unit,
    onDelete: () -> Unit, onLeave: () -> Unit, onShare: (String) -> Unit, onPeople: () -> Unit, myName: String, now: Instant,
) {
    val c = Theme.colors
    val share = circleShareText(circle, myName, now)
    var more by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().glass(CardShape, lift = false).padding(JarDims.panePad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(circle.name, style = Theme.type.title)
                val jarsText = stringResource(Res.string.sheet_circle_jars, jars)
                Text(if (maker) jarsText + " · " + stringResource(Res.string.sheet_circle_you_made) else jarsText, style = Theme.type.small.copy(color = c.inkMuted))
            }
            if (maker) Text(circle.code, Modifier.padding(top = 4.dp), style = Theme.type.label.copy(color = c.inkMuted))
            else {
                TextAction(stringResource(Res.string.circle_invite), { onShare(share) }, enabled = enabled)
                val desc = stringResource(Res.string.sheet_circle_more, circle.name)
                Box(Modifier.size(JarDims.touch).clickable(enabled = enabled, role = Role.Button) { more = !more }.semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
                    Text("⋯", style = Theme.type.title)
                }
            }
        }
        if (maker) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(Res.string.circle_invite), enabled, Modifier.weight(1f)) { onShare(share) }
                Pill(stringResource(Res.string.sheet_circle_rename), enabled, Modifier.weight(1f)) { onAsk(Ask.Rename) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(Res.string.sheet_circle_people), enabled, Modifier.weight(1f), onClick = onPeople)
                Pill(stringResource(Res.string.sheet_circle_new_code), enabled, Modifier.weight(1f)) { onAsk(Ask.NewCode) }
            }
            if (hasNotes) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.sheet_circle_has_notes), Modifier.weight(1f), style = Theme.type.small.copy(color = c.inkMuted))
                TextAction(stringResource(Res.string.sheet_circle_leave), { onAsk(Ask.Leave) }, enabled = enabled)
            } else TextAction(stringResource(Res.string.sheet_circle_delete), { onAsk(Ask.Delete) }, enabled = enabled, muted = true)
        } else if (more) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(Res.string.sheet_circle_people), enabled, Modifier.weight(1f), onClick = onPeople)
                Pill(stringResource(Res.string.sheet_circle_leave), enabled, Modifier.weight(1f)) { onAsk(Ask.Leave) }
            }
        }
        when (asking) {
            Ask.Rename -> Column(verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                JarField(newName, onNewName, stringResource(Res.string.sheet_circle_name_label))
                GlassButton(stringResource(Res.string.sheet_circle_save), onRename, enabled = enabled && newName.isNotBlank())
                TextAction(stringResource(Res.string.circle_leave_keep), onCancel)
            }
            Ask.Leave -> Column(verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                Text(stringResource(Res.string.circle_leave_title, circle.name), style = Theme.type.title)
                Text(stringResource(Res.string.circle_leave_body), style = Theme.type.body)
                GlassButton(stringResource(Res.string.circle_leave_confirm), onLeave, enabled = enabled)
                TextAction(stringResource(Res.string.circle_leave_keep), onCancel)
            }
            Ask.NewCode -> Column(verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                Text(stringResource(Res.string.sheet_circle_new_code_title), style = Theme.type.title)
                Text(stringResource(Res.string.sheet_circle_new_code_body), style = Theme.type.body)
                GlassButton(stringResource(Res.string.sheet_circle_new_code_confirm), onNewCode, enabled = enabled)
                TextAction(stringResource(Res.string.circle_leave_keep), onCancel)
            }
            Ask.Delete -> Column(verticalArrangement = Arrangement.spacedBy(JarDims.tight)) {
                Text(stringResource(Res.string.sheet_circle_delete_title, circle.name), style = Theme.type.title)
                Text(stringResource(Res.string.sheet_circle_delete_body), style = Theme.type.body)
                GlassButton(stringResource(Res.string.sheet_circle_delete_confirm), onDelete, enabled = enabled)
                TextAction(stringResource(Res.string.circle_leave_keep), onCancel)
            }
            null -> Unit
        }
    }
}

/** A 48 dp outlined action pill inside a card. */
@Composable
private fun Pill(text: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.defaultMinSize(minHeight = JarDims.touch).glass(PillShape, lift = false).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) { Text(text, style = Theme.type.body.copy(color = if (enabled) Theme.colors.ink else Theme.colors.inkMuted)) }
}
