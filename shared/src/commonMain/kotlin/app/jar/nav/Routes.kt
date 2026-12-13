package app.jar.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import app.jar.circle.Circle
import app.jar.circle.Member
import app.jar.jar.Invite
import app.jar.jar.Jar
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
sealed interface Route {
    @Serializable data object Circles : Route
    @Serializable data object Profile : Route
    @Serializable data class CircleR(val circle: Circle) : Route
    @Serializable data class NewJar(val circle: Circle?, val jars: List<Jar>, val mates: List<Member>) : Route
    @Serializable data class JoinDuo(val invite: Invite.Duo) : Route
    /** `jar/{jarId}`: the jar screen is Task 9. */
    @Serializable data class JarR(val id: String) : Route
}

private val routes = ListSerializer(Route.serializer())

/** The back stack, kept across rotation and process death as one JSON string. */
@Composable
fun rememberBackStack(): SnapshotStateList<Route> = rememberSaveable(
    saver = Saver(
        save = { Json.encodeToString(routes, it.toList()) },
        restore = { mutableStateListOf<Route>().apply { addAll(Json.decodeFromString(routes, it)) } },
    ),
) { mutableStateListOf<Route>(Route.Circles) }
