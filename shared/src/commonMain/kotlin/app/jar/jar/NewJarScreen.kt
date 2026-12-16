package app.jar.jar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.circle.Member
import app.jar.ui.components.BackChevron
import app.jar.ui.components.Backdrop
import app.jar.ui.components.ChoiceChip
import app.jar.ui.components.GroupLabel
import app.jar.ui.components.JarField
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.TextAction
import app.jar.ui.openingDate
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.LocalMotion
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.newjar_close
import jar.shared.generated.resources.newjar_friend
import jar.shared.generated.resources.newjar_friend_sub
import jar.shared.generated.resources.newjar_friend_sub_mates
import jar.shared.generated.resources.newjar_group_alone
import jar.shared.generated.resources.newjar_group_anyone
import jar.shared.generated.resources.newjar_group_people
import jar.shared.generated.resources.newjar_me
import jar.shared.generated.resources.newjar_me_sub
import jar.shared.generated.resources.newjar_name
import jar.shared.generated.resources.newjar_seal_friend
import jar.shared.generated.resources.newjar_seal_group
import jar.shared.generated.resources.newjar_seal_me
import jar.shared.generated.resources.newjar_send_link
import jar.shared.generated.resources.newjar_start
import jar.shared.generated.resources.newjar_start_group
import jar.shared.generated.resources.newjar_start_neither
import jar.shared.generated.resources.newjar_start_nobody
import jar.shared.generated.resources.newjar_start_unnamed
import jar.shared.generated.resources.newjar_title
import jar.shared.generated.resources.newjar_who
import kotlin.time.Instant
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Name it and say who it is with; anything can go in. Every path goes straight to the jar; one with no friend yet offers Invite there. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewJarScreen(model: NewJarModel, now: Instant, onOpenJar: (String) -> Unit, onStartGroup: () -> Unit, onClose: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val created = state.created
    LaunchedEffect(created?.id) { if (created != null) onOpenJar(created.id) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val still = LocalMotion.current.reduce
    var whoTop by remember { mutableIntStateOf(0) }
    val name = state.name.trim()
    /** Out of the keyboard's way, to the first thing still to fill in. */
    fun showMissing() {
        focus.clearFocus()
        val to = if (name.isEmpty()) 0 else whoTop
        scope.launch { if (still) scroll.scrollTo(to) else scroll.animateScrollTo(to) }
    }
    Backdrop {
        // The keyboard pushes the button up with it, so naming the jar and starting it needs no extra tap.
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = JarDims.listPad).padding(top = JarDims.tight, bottom = JarDims.gap), verticalArrangement = Arrangement.spacedBy(GAP)) {
            BackChevron(onClose, stringResource(Res.string.newjar_close))
            Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(GAP)) {
                Text(
                    stringResource(Res.string.newjar_title), Modifier.semantics { heading() },
                    style = Theme.type.display,
                )
                JarField(
                    state.name, model::setName, stringResource(Res.string.newjar_name),
                    textStyle = Theme.type.title.copy(fontSize = 18.sp),
                    singleLine = false, // a long name wraps, so all of it shows
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                )
                Column(Modifier.onPlaced { whoTop = it.positionInParent().y.toInt() }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroupLabel(stringResource(Res.string.newjar_who))
                    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.groups.forEach { g ->
                            val on = state.with == With.Group(g.id)
                            val people = state.members[g.id]?.size?.let {
                                if (it <= 1) stringResource(Res.string.newjar_group_alone) else stringResource(Res.string.newjar_group_people, it)
                            }
                            val anyone = if (on) stringResource(Res.string.newjar_group_anyone) else null
                            WhoRow(g.name, listOfNotNull(people, anyone).joinToString(". "), on) { model.pick(With.Group(g.id)) }
                        }
                        WhoRow(
                            stringResource(Res.string.newjar_friend),
                            stringResource(if (state.mates.isEmpty()) Res.string.newjar_friend_sub else Res.string.newjar_friend_sub_mates),
                            state.with == With.Friend,
                        ) { model.pick(With.Friend) }
                        if (state.with == With.Friend && state.mates.isNotEmpty()) Mates(state.mates, state.friend, model::pickFriend)
                        WhoRow(stringResource(Res.string.newjar_me), stringResource(Res.string.newjar_me_sub), state.with == With.Me) { model.pick(With.Me) }
                    }
                    if (state.groups.isEmpty()) TextAction(stringResource(Res.string.newjar_start_group), onStartGroup, Modifier.offset(x = (-8).dp))
                }
                val seal = when (state.with) {
                    null -> null
                    is With.Group -> Res.string.newjar_seal_group
                    With.Friend -> Res.string.newjar_seal_friend
                    With.Me -> Res.string.newjar_seal_me
                }
                if (seal != null) Text(stringResource(seal, openingDate()), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
            }
            // Beside the button, so a failed start is seen wherever the page is scrolled.
            state.error?.let { Text(it.text(), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Theme.type.body) }
            PrimaryButton(
                when {
                    name.isEmpty() && state.with == null -> stringResource(Res.string.newjar_start_neither)
                    name.isEmpty() -> stringResource(Res.string.newjar_start_unnamed)
                    state.with == null -> stringResource(Res.string.newjar_start_nobody)
                    else -> stringResource(Res.string.newjar_start, name)
                },
                { if (state.canStart) model.create() else showMissing() },
                enabled = !state.creating && created == null, dim = !state.canStart,
            )
        }
    }
}

private val GAP = 14.dp
private val WhoShape = RoundedCornerShape(20.dp)

/** One choice of who the jar is with: a radio row, ringed when picked. */
@Composable
private fun WhoRow(title: String, sub: String, on: Boolean, onPick: () -> Unit) {
    val c = Theme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(WhoShape).background(c.paper)
            .border(if (on) 2.dp else 1.dp, if (on) c.accent else c.line, WhoShape)
            .selectable(on, role = Role.RadioButton, onClick = onPick).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(on, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = c.accent, unselectedColor = c.inkMuted))
        Column(Modifier.weight(1f)) {
            Text(title, style = Theme.type.body.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold))
            if (sub.isNotEmpty()) Text(sub, style = Theme.type.small.copy(color = c.inkMuted))
        }
    }
}

/** The people I share a group with, and "Send a link" for anyone else. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Mates(mates: List<Member>, friend: Member?, onPick: (Member?) -> Unit) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        mates.forEach { m -> ChoiceChip(m.displayName, friend?.userId == m.userId, { onPick(m) }) }
        ChoiceChip(stringResource(Res.string.newjar_send_link), friend == null, { onPick(null) })
    }
}
