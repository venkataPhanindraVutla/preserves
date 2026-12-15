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
    @SerialName("created_by") val createdBy: String? = null,
)

/** A profile row, seen as a member of a circle or jar. */
@Serializable
data class Member(
    @SerialName("id") val userId: String,
    @SerialName("display_name") val displayName: String,
    val avatar: String,
)

enum class JoinResult { Joined, AlreadyMember, NotFound, TooManyTries }

/** Raised by the manage functions: only the maker (created_by) may do this. */
class NotMaker : Exception("not_maker")

/** Raised by delete_circle while any jar in the circle holds a note. */
class CircleHasNotes : Exception("has_notes")
