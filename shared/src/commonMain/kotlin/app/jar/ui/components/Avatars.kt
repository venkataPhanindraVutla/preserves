package app.jar.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.jar.ui.theme.Jar
import app.jar.ui.theme.LightColors
import jar.shared.generated.resources.Res
import jar.shared.generated.resources.face_bear
import jar.shared.generated.resources.face_bunny
import jar.shared.generated.resources.face_cat
import jar.shared.generated.resources.face_cloud
import jar.shared.generated.resources.face_duck
import jar.shared.generated.resources.face_elephant
import jar.shared.generated.resources.face_fox
import jar.shared.generated.resources.face_frog
import jar.shared.generated.resources.face_hedgehog
import jar.shared.generated.resources.face_lamb
import jar.shared.generated.resources.face_little_bird
import jar.shared.generated.resources.face_mushroom
import jar.shared.generated.resources.face_panda
import jar.shared.generated.resources.face_penguin
import jar.shared.generated.resources.face_snail
import jar.shared.generated.resources.face_squirrel
import jar.shared.generated.resources.face_strawberry
import jar.shared.generated.resources.face_sunflower
import jar.shared.generated.resources.face_teddy
import jar.shared.generated.resources.face_whale
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private class Character(val name: StringResource, val picture: DrawableResource)

/**
 * The twenty characters, by the emoji kept in the profile's avatar text: Preserves 1.2.0 shows the emoji itself.
 * An avatar that is not here (a face picked before Emoria) keeps showing as its emoji.
 */
private val Characters = linkedMapOf(
    "🐼" to Character(Res.string.face_panda, Res.drawable.face_panda), "🌻" to Character(Res.string.face_sunflower, Res.drawable.face_sunflower),
    "🐻" to Character(Res.string.face_bear, Res.drawable.face_bear), "🐰" to Character(Res.string.face_bunny, Res.drawable.face_bunny),
    "🦊" to Character(Res.string.face_fox, Res.drawable.face_fox), "🐸" to Character(Res.string.face_frog, Res.drawable.face_frog),
    "🦆" to Character(Res.string.face_duck, Res.drawable.face_duck), "🐧" to Character(Res.string.face_penguin, Res.drawable.face_penguin),
    "🦔" to Character(Res.string.face_hedgehog, Res.drawable.face_hedgehog), "🐱" to Character(Res.string.face_cat, Res.drawable.face_cat),
    "🐘" to Character(Res.string.face_elephant, Res.drawable.face_elephant), "🐿️" to Character(Res.string.face_squirrel, Res.drawable.face_squirrel),
    "🐳" to Character(Res.string.face_whale, Res.drawable.face_whale), "🍄" to Character(Res.string.face_mushroom, Res.drawable.face_mushroom),
    "🐌" to Character(Res.string.face_snail, Res.drawable.face_snail), "🧸" to Character(Res.string.face_teddy, Res.drawable.face_teddy),
    "🐑" to Character(Res.string.face_lamb, Res.drawable.face_lamb), "🍓" to Character(Res.string.face_strawberry, Res.drawable.face_strawberry),
    "☁️" to Character(Res.string.face_cloud, Res.drawable.face_cloud), "🐦" to Character(Res.string.face_little_bird, Res.drawable.face_little_bird),
)

val Avatars = Characters.keys.toList()

/** Someone's character; the emoji itself when it is not one of ours, or the first letter of [name] when there is none. Decorative: the name is beside it. */
@Composable
fun Face(avatar: String, name: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val who = Characters[avatar]
    if (who != null) return Image(painterResource(who.picture), null, modifier.size(size).clip(CircleShape))
    val c = Jar.colors
    Box(modifier.size(size).background(c.gold, CircleShape).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        // Sized by the circle, not the phone's text size, so it never spills out.
        Text(avatar.ifBlank { name.take(1).uppercase() }, style = Jar.type.small.copy(fontSize = (size.value * 0.46f / LocalDensity.current.fontScale).sp, fontWeight = FontWeight.SemiBold, color = LightColors.ink))
    }
}

/** All twenty, five to a row; the picked one is ringed. */
@Composable
fun AvatarPicker(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = Jar.colors
    Column(modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Characters.entries.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (emoji, who) ->
                    val on = emoji == selected
                    val description = stringResource(who.name)
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).selectable(on, role = Role.RadioButton, onClick = { onSelect(emoji) })
                            .let { if (on) it.border(3.dp, c.accent, CircleShape) else it }.padding(5.dp).semantics { contentDescription = description },
                    ) { Image(painterResource(who.picture), null, Modifier.fillMaxSize()) }
                }
            }
        }
    }
}
