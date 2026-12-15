package app.jar.jar

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jar.circle.Circle
import app.jar.circle.Member
import app.jar.seal.Openings
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.ui.components.AccentHeading
import app.jar.ui.components.Backdrop
import app.jar.ui.components.CalmShapes
import app.jar.ui.components.ChoiceChip
import app.jar.ui.components.FriendDot
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.SectionLabel
import app.jar.ui.components.BackChevron
import app.jar.ui.label
import app.jar.ui.openingDate
import app.jar.ui.text
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.PaneShape
import app.jar.ui.theme.glass
import jar.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/**
 * Pick a kind, then who reads it. [myName] signs the duo invite link. A duo made without a friend opens the share sheet
 * with its invite link, then the jar; every other path goes straight to the jar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewJarScreen(
    model: NewJarModel, circleName: String?, myName: String, now: Instant, onShare: (String) -> Unit, onOpenJar: (String) -> Unit, onClose: () -> Unit,
    /** Opened from Home: pick one of these circles, or null for a duo. Empty when opened from a circle. */
    circles: List<Circle> = emptyList(), onPickCircle: (Circle?) -> Unit = {},
) {
    val state by model.state.collectAsStateWithLifecycle()
    val created = state.created
    val duoShare = created?.takeIf { it.visibility == Visibility.Duo && state.friend == null }?.let { duoShareLink(it, myName) }
    val shareText = created?.let { stringResource(Res.string.share_duo, it.kind.label(), it.code.orEmpty(), duoShare.orEmpty()) }
    LaunchedEffect(created?.id) {
        if (created != null) {
            if (duoShare != null && shareText != null) onShare(shareText)
            onOpenJar(created.id)
        }
    }
    val c = Theme.colors
    Backdrop({ CalmShapes() }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(JarDims.screenPad), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackChevron(onClose, stringResource(Res.string.newjar_close), c.ink)
                if (circleName != null) Text(circleName, style = Theme.type.body)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(JarDims.gap)) {
                AccentHeading(stringResource(Res.string.newjar_title_prefix), stringResource(Res.string.newjar_title_accent))
                if (circles.isNotEmpty()) {
                    SectionLabel(stringResource(Res.string.newjar_where))
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        circles.forEach { c -> ChoiceChip(c.name, c.name == circleName, { onPickCircle(c) }) }
                        ChoiceChip(stringResource(Res.string.who_duo_title), circleName == null, { onPickCircle(null) })
                    }
                }
                SectionLabel(stringResource(Res.string.newjar_what))
                KindChips(state.kind, model::pickKind)
                SectionLabel(stringResource(Res.string.newjar_who))
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val fromCircle = circleName != null
                    if (fromCircle) {
                        WhoCard(Visibility.Private, state.visibility, Res.string.who_me_title, Res.string.who_me_sub, model::pickVisibility)
                        WhoCard(Visibility.Circle, state.visibility, Res.string.who_all_title, Res.string.who_all_sub, model::pickVisibility)
                    }
                    WhoCard(Visibility.Duo, state.visibility, Res.string.who_duo_title, Res.string.who_duo_sub, model::pickVisibility) {
                        FriendPicker(model.mates, state.friend, model::pickFriend)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val date = openingDate(maxOf(now, Openings.start))
                    Text(
                        if (state.visibility == Visibility.Private) stringResource(Res.string.seal_private, date) else stringResource(Res.string.seal_shared, date),
                        style = Theme.type.small.copy(color = c.inkMuted),
                    )
                }
                state.error?.let { Text(it.text(), style = Theme.type.body) }
            }
            PrimaryButton(ctaText(state), model::create, enabled = !state.creating)
        }
    }
}

@Composable
private fun ctaText(s: NewJarState): String = when (val cta = s.cta) {
    is Cta.CreateWithFriend -> stringResource(Res.string.cta_with_friend, cta.name)
    Cta.CreateAndInvite -> stringResource(Res.string.cta_invite)
    is Cta.OpenExisting -> stringResource(if (cta.jar.visibility == Visibility.Private) Res.string.cta_open_private else Res.string.cta_open_circle, cta.jar.kind.label())
    Cta.Create -> if (s.visibility == Visibility.Private) stringResource(Res.string.cta_create_private, s.kind.label()) else stringResource(Res.string.cta_create_circle)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KindChips(selected: JarKind, onPick: (JarKind) -> Unit) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        JarKind.entries.forEach { k -> ChoiceChip(k.label(), k == selected, { onPick(k) }) }
    }
}

@Composable
private fun WhoCard(
    value: Visibility,
    current: Visibility,
    title: org.jetbrains.compose.resources.StringResource,
    sub: org.jetbrains.compose.resources.StringResource,
    onPick: (Visibility) -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
    val on = value == current
    Column(
        Modifier.fillMaxWidth().glass(PaneShape, lift = false).let { if (on) it.border(1.5.dp, Theme.colors.ink, PaneShape) else it }.padding(JarDims.panePad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton) { onPick(value) }) {
            Text(stringResource(title), style = Theme.type.title)
            Text(stringResource(sub), style = Theme.type.small.copy(color = Theme.colors.inkMuted))
        }
        if (on) extra?.invoke()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FriendPicker(mates: List<Member>, friend: Member?, onPick: (Member?) -> Unit) {
    val c = Theme.colors
    val fills = listOf(c.teal, c.mustard, c.terracotta, c.olive)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        mates.forEachIndexed { i, m ->
            FriendDot(m.displayName.take(1).uppercase(), fills[i % fills.size], friend?.userId == m.userId, { onPick(m) }, stringResource(Res.string.newjar_friend_desc, m.displayName))
        }
        ChoiceChip(stringResource(Res.string.newjar_invite_link), friend == null, { onPick(null) })
    }
}
