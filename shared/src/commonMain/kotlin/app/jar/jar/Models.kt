package app.jar.jar

import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class Jar(
    val id: String,
    @SerialName("circle_id") val circleId: String? = null,
    @SerialName("kind_key") val kind: JarKind,
    val visibility: Visibility,
    val code: String? = null,
) {
    val inviteLink get() = code?.let { "app.jar://duo/$it" }
}

@Serializable
data class JarSummary(
    @SerialName("my_notes") val myNotes: Int,
    @SerialName("total_notes") val totalNotes: Int,
    @SerialName("my_weeks") val myWeeks: Int,
    @SerialName("dropped_this_week") val droppedThisWeek: Boolean,
    @SerialName("next_opening") val nextOpening: Instant,
)

@Serializable
data class Streak(
    @SerialName("user_id") val userId: String,
    @SerialName("display_name") val displayName: String,
    val avatar: String,
    @SerialName("dropped_this_week") val droppedThisWeek: Boolean,
)

enum class JarJoinResult { Joined, AlreadyMember, NotFound, Full, TooManyTries }
