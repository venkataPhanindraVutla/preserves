package app.jar.jar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import app.jar.note.Visibility
import app.jar.ui.components.GlassButton
import app.jar.ui.components.JarField
import app.jar.ui.components.TextAction
import app.jar.ui.theme.Jar as Theme
import app.jar.ui.theme.JarDims
import app.jar.ui.theme.LocalHazeState
import jar.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

private enum class Step { Menu, Rename, Leave }

/**
 * The jar's ⋯ sheet: Invite again (shared jars), Rename (maker only) and Leave this jar, which asks first.
 * [openingDay] fills the shared-jar leave copy ("30 June").
 */
@Composable
fun BoxScope.JarMenu(
    jar: Jar, maker: Boolean, openingDay: String,
    onInvite: () -> Unit, onRename: (String?) -> Unit, onLeave: () -> Unit, onClose: () -> Unit,
) {
    var step by remember { mutableStateOf(Step.Menu) }
    var name by remember { mutableStateOf(jar.name.orEmpty()) }
    val c = Theme.colors
    val shared = jar.visibility != Visibility.Private
    val leaveCopy = when {
        jar.leaveDeletes -> stringResource(Res.string.jar_leave_last)
        shared -> stringResource(Res.string.jar_leave_shared, openingDay)
        else -> stringResource(Res.string.jar_leave_private)
    }
    // A full duo has nobody left to invite.
    val canInvite = shared && !(jar.visibility == Visibility.Duo && jar.memberCount >= 2)
    Box(Modifier.matchParentSize().background(c.ink.copy(alpha = 0.38f)).pointerInput(Unit) { detectTapGestures { onClose() } })
    // Solid ground, like the circles sheet: no blur shows through.
    CompositionLocalProvider(LocalHazeState provides null) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(c.ground, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (step) {
                Step.Menu -> {
                    if (canInvite) MenuRow(
                        stringResource(Res.string.jar_menu_invite),
                        stringResource(if (jar.visibility == Visibility.Duo) Res.string.jar_menu_invite_duo else Res.string.jar_menu_invite_circle),
                    ) { onInvite(); onClose() }
                    // A private jar is shared per kind, so it has no name of its own.
                    if (maker && jar.visibility != Visibility.Private) MenuRow(stringResource(Res.string.jar_menu_rename), stringResource(Res.string.jar_menu_rename_sub)) { step = Step.Rename }
                    MenuRow(stringResource(Res.string.jar_menu_leave), leaveCopy) { step = Step.Leave }
                    TextAction(stringResource(Res.string.jar_menu_cancel), onClose, Modifier.align(Alignment.CenterHorizontally))
                }
                Step.Rename -> {
                    JarField(name, { name = it.take(MAX_NAME) }, stringResource(Res.string.jar_rename_label))
                    // An empty name clears it.
                    GlassButton(stringResource(Res.string.jar_rename_save), { onRename(name.trim().ifEmpty { null }); onClose() })
                    TextAction(stringResource(Res.string.jar_menu_cancel), onClose, Modifier.align(Alignment.CenterHorizontally))
                }
                Step.Leave -> {
                    Text(stringResource(Res.string.jar_leave_title), style = Theme.type.title)
                    Text(leaveCopy, style = Theme.type.body)
                    GlassButton(stringResource(Res.string.jar_leave_confirm), { onLeave(); onClose() })
                    TextAction(stringResource(Res.string.jar_leave_stay), onClose, Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
    }
}

private const val MAX_NAME = 40

@Composable
private fun MenuRow(title: String, sub: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = JarDims.touch).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, style = Theme.type.title)
        Text(sub, style = Theme.type.small.copy(color = Theme.colors.inkMuted))
    }
}
