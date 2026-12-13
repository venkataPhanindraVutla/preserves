package app.jar.note

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

@Serializable
data class EditableNote(
    val id: String,
    @SerialName("jar_id") val jarId: String,
    @SerialName("created_at") val createdAt: Instant,
    val body: String? = null,
    @SerialName("link_url") val linkUrl: String? = null,
    @SerialName("place_name") val placeName: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    @SerialName("photo_path") val photoPath: String? = null,
    @SerialName("voice_path") val voicePath: String? = null,
) {
    val sealsAt get() = createdAt + 24.hours
}

enum class DropResult { Dropped, AlreadyDropped, NotMember, NotStarted, Invalid }
