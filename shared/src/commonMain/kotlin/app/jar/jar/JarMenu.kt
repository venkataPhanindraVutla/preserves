package app.jar.jar

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.sp
import app.jar.ui.components.BottomSheet
import app.jar.ui.components.JarField
import app.jar.ui.components.PrimaryButton
import app.jar.ui.components.SoftButton
import app.jar.ui.components.TextAction
import app.jar.ui.theme.Jar as Theme
import jar.shared.generated.resources.*
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.jar_cancel
import jar.shared.generated.resources.jar_delete_body
import jar.shared.generated.resources.jar_delete_confirm
import jar.shared.generated.resources.jar_delete_title
import jar.shared.generated.resources.jar_leave_alone
import jar.shared.generated.resources.jar_leave_confirm
import jar.shared.generated.resources.jar_leave_last
import jar.shared.generated.resources.jar_leave_shared
import jar.shared.generated.resources.jar_leave_stay
import jar.shared.generated.resources.jar_leave_title
import jar.shared.generated.resources.jar_rename_label
import jar.shared.generated.resources.jar_rename_save
import org.jetbrains.compose.resources.stringResource

/** The two sheets the jar's buttons open. */
enum class JarSheet { Rename, Leave }

/**
 * The jar's Rename and Leave sheets, opened by their buttons; Leave asks first. With [onlyMe] in it leaving is deleting,
 * and says so; [maybeOnlyMe] is when that is not known yet. [alone]: nobody else is left in the jar's group. [openingDay] fills the shared-jar leave copy ("31 December").
 */
@Composable
fun BoxScope.JarMenu(
    sheet: JarSheet, jar: Jar, onlyMe: Boolean, maybeOnlyMe: Boolean, alone: Boolean, openingDay: String,
    onRename: (String?) -> Unit, onLeave: () -> Unit, onClose: () -> Unit,
) {
    var name by remember { mutableStateOf(jar.name.orEmpty()) }
    val leaveCopy = when {
        onlyMe -> stringResource(Res.string.jar_delete_body)
        maybeOnlyMe -> stringResource(Res.string.jar_leave_last)
        alone -> stringResource(Res.string.jar_leave_alone)
        else -> stringResource(Res.string.jar_leave_shared, openingDay)
    }
    BottomSheet(onClose) {
        when (sheet) {
            JarSheet.Rename -> {
                // An empty name clears it.
                RenameField(name, { name = it }, stringResource(Res.string.jar_rename_label))
                PrimaryButton(stringResource(Res.string.jar_rename_save), { onRename(name.trim().ifEmpty { null }); onClose() })
                TextAction(stringResource(Res.string.jar_cancel), onClose, Modifier.align(Alignment.CenterHorizontally))
            }
            JarSheet.Leave -> {
                Text(stringResource(if (onlyMe) Res.string.jar_delete_title else Res.string.jar_leave_title), style = Theme.type.title)
                Text(leaveCopy, style = Theme.type.body)
                SoftButton(stringResource(if (onlyMe) Res.string.jar_delete_confirm else Res.string.jar_leave_confirm), { onLeave(); onClose() })
                TextAction(stringResource(if (onlyMe) Res.string.jar_cancel else Res.string.jar_leave_stay), onClose, Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

/** A name that wraps so all of it shows, but stays one line of text of at most [MAX_JAR_NAME] letters, never ending in half an emoji. */
@Composable
fun RenameField(value: String, onChange: (String) -> Unit, label: String) = JarField(
    value, { raw -> onChange(raw.replace('\n', ' ').take(MAX_JAR_NAME).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }) },
    label, textStyle = Theme.type.title.copy(fontSize = 18.sp), singleLine = false,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
)
