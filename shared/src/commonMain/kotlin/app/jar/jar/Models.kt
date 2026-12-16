package app.jar.jar

import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Jar(
    val id: String,
    @SerialName("circle_id") val circleId: String? = null,
    @SerialName("kind_key") val kind: JarKind,
    val visibility: Visibility,
    val code: String? = null,
    val name: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    /** Set from Home's list only: seats taken (a duo leaver's seat counts) and whether leaving deletes the jar. */
    @SerialName("member_count") val memberCount: Int = 0,
    @SerialName("leave_deletes") val leaveDeletes: Boolean = false,
) {
    val inviteLink get() = code?.let { "${INVITE_BASE}?j=$it" }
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
    /** How many notes this person has in the jar. */
    val notes: Int = 0,
)

enum class JarJoinResult { Joined, AlreadyMember, NotFound, Full, TooManyTries }

/** One row of `my_jars()`: a jar with what Home needs to show it. */
@Serializable
data class HomeJar(
    val id: String,
    @SerialName("circle_id") val circleId: String? = null,
    @SerialName("circle_name") val circleName: String? = null,
    @SerialName("kind_key") val kind: JarKind,
    val visibility: Visibility,
    val name: String? = null,
    val code: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("member_count") val memberCount: Int,
    @SerialName("dropped_count") val droppedCount: Int,
    /** True when I have a note in this jar from the last 7 days; false means it is waiting for me. */
    @SerialName("my_dropped") val myDropped: Boolean,
    @SerialName("next_opening") val nextOpening: Instant,
    @SerialName("partner_name") val partnerName: String? = null,
    @SerialName("my_last_note") val myLastNote: Instant? = null,
    /** A personal jar, or a duo where I am the only one in it: leaving deletes the jar and its notes. */
    @SerialName("leave_deletes") val leaveDeletes: Boolean = false,
    /** Latest opening of notes I can read, and how many opened with it. */
    @SerialName("opened_at") val openedAt: Instant? = null,
    @SerialName("opened_count") val openedCount: Int = 0,
    /** Notes still sealed in the jar, counted as [JarSummary] does; null in a list an older version saved. */
    @SerialName("sealed_count") val sealedCount: Int? = null,
) {
    fun toJar() = Jar(id, circleId, kind, visibility, code, name, createdBy, memberCount, leaveDeletes)
}

/** One past opening of a jar, with how many of its memories I can read; a jar has one for each year it opened. */
@Serializable
data class Opening(@SerialName("jar_id") val jarId: String, @SerialName("opened_at") val openedAt: Instant, val notes: Int)

/** A jar counts as opened for a week after its latest opening. */
fun HomeJar.isOpened(now: Instant): Boolean =
    openedCount > 0 && openedAt != null && now < openedAt + 7.days
