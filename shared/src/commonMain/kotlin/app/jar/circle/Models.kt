package app.jar.circle

import kotlinx.datetime.LocalTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Circle(
    val id: String,
    val name: String,
    val code: String,
    @SerialName("reminder_weekday") val reminderWeekday: Int,
    @SerialName("reminder_time") val reminderTime: LocalTime,
)

/** A profile row, seen as a member of a circle or jar. */
@Serializable
data class Member(
    @SerialName("id") val userId: String,
    @SerialName("display_name") val displayName: String,
    val avatar: String,
)

enum class JoinResult { Joined, AlreadyMember, NotFound, TooManyTries }
