package app.jar.note

import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A note that has opened. [authorName] is null when the author's profile did not come back (they left, or it could not be read). */
@Serializable
data class OpenedNote(
    val id: String,
    @SerialName("author_id") val authorId: String,
    @SerialName("created_at") val createdAt: Instant,
    val body: String? = null,
    @SerialName("link_url") val linkUrl: String? = null,
    @SerialName("place_name") val placeName: String? = null,
    @SerialName("photo_path") val photoPath: String? = null,
    @SerialName("voice_path") val voicePath: String? = null,
    val authorName: String? = null,
    val authorAvatar: String? = null,
)
