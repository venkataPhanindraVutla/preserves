package app.jar.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.jar.account.Profile
import app.jar.ui.theme.Jar
import app.jar.ui.theme.RowShape
import app.jar.ui.theme.lifted
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.shelf_dark
import jar.shared.generated.resources.shelf_light
import jar.shared.generated.resources.tab_home
import jar.shared.generated.resources.tab_opened
import jar.shared.generated.resources.tab_profile
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

enum class Tab(val icon: String, val title: StringResource) {
    Home(ICON_HOME, Res.string.tab_home), Opened(ICON_OPENED, Res.string.tab_opened), Profile(ICON_ME, Res.string.tab_profile)
}

/** The three places in the app, always in reach. */
@Composable
fun BottomBar(on: Tab, onPick: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val c = Jar.colors
    Row(
        modifier.fillMaxWidth().lifted(RowShape, 6.dp).background(if (c.dark) c.page.first() else c.paper, RowShape).padding(horizontal = 8.dp, vertical = 5.dp).selectableGroup(),
    ) {
        Tab.entries.forEach { t ->
            val here = t == on
            val color = if (here) c.accent else c.inkMuted
            Column(
                Modifier.weight(1f).heightIn(min = 52.dp).clip(RowShape).selectable(here, role = Role.Tab, onClick = { onPick(t) }),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                PathIcon(t.icon, color, 23.dp, if (here) 2f else 1.7f)
                Text(stringResource(t.title), style = Jar.type.small.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = if (here) FontWeight.SemiBold else FontWeight.Medium, color = color), maxLines = 1)
            }
        }
    }
}

/** The wooden shelf the jars stand on. Decorative. */
@Composable
fun Shelf(modifier: Modifier = Modifier) =
    Image(painterResource(if (Jar.colors.dark) Res.drawable.shelf_dark else Res.drawable.shelf_light), null, modifier.fillMaxWidth().height(26.dp), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
