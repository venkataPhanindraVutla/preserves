package app.jar.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import app.jar.circle.Circle
import app.jar.jar.Invite
import app.jar.jar.Opening
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
sealed interface Route {
    @Serializable data object Home : Route
    @Serializable data object Profile : Route
    /** The years you've opened. */
    @Serializable data object Past : Route
    /** One opening of one jar, whenever it was. */
    @Serializable data class OpenedR(val opening: Opening) : Route
    @Serializable data class CircleR(val circle: Circle) : Route
    @Serializable data class NewJar(val circle: Circle?) : Route
    @Serializable data class JoinCircle(val invite: Invite.Circle) : Route
    @Serializable data class JoinDuo(val invite: Invite.Duo) : Route
    /** `jar/{jarId}`: the jar screen is Task 9. */
    @Serializable data class JarR(val id: String) : Route
}

private val routes = ListSerializer(Route.serializer())

/** The back stack as one JSON string. A stack saved by an older build (it names a route that is gone) restores as a fresh Home. */
val BackStackSaver = Saver<SnapshotStateList<Route>, String>(
    save = { Json.encodeToString(routes, it.toList()) },
    restore = { json ->
        mutableStateListOf<Route>().apply { addAll(runCatching { Json.decodeFromString(routes, json) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: listOf(Route.Home)) }
    },
)

/** The back stack, kept across rotation and process death. */
@Composable
fun rememberBackStack(): SnapshotStateList<Route> = rememberSaveable(saver = BackStackSaver) { mutableStateListOf<Route>(Route.Home) }
