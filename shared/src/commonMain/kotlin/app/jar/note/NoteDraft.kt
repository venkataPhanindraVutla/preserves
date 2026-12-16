package app.jar.note

import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class NoteDraft(
    val id: String,
    val jarId: String,
    val kind: JarKind,
    val writtenAt: Instant,
    val body: String = "",
    val linkUrl: String? = null,
    val placeName: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val photoFile: String? = null,
    val voiceFile: String? = null,
    /** Set when the server refused this draft for good; kept so the UI can show it. */
    val failed: DropResult? = null,
    /** Who wrote it; only that user's uploads and jar screens see it. Null in drafts saved before this field existed. */
    val authorId: String? = null,
    /** Its jar's name, for when the note can't be added and the jar is gone by then. */
    val jarName: String? = null,
)

enum class DraftProblem { Empty, TooLong, BadLink, NeedsPlace, NotAllowed }

// The database counts code points; a surrogate pair is one character.
internal fun String.charCount() = count { !it.isLowSurrogate() }

private val httpLink = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)

/** Mirrors note_valid in the database (paths aside: files are named by the client at upload). */
fun NoteDraft.problem(): DraftProblem? {
    val hasPlace = placeName != null || lat != null || lng != null
    if (linkUrl != null && !kind.allowsLink) return DraftProblem.NotAllowed
    if (photoFile != null && !kind.allowsPhoto) return DraftProblem.NotAllowed
    if (hasPlace && !kind.allowsPlace) return DraftProblem.NotAllowed
    if (body.charCount() > kind.maxBody) return DraftProblem.TooLong
    if (linkUrl != null && (linkUrl.charCount() > 2000 || !httpLink.matches(linkUrl))) return DraftProblem.BadLink
    if (kind.allowsPlace) {
        val ok = !placeName.isNullOrBlank() && placeName.charCount() <= 200 &&
            lat != null && lat in -90.0..90.0 && lng != null && lng in -180.0..180.0
        if (!ok) return DraftProblem.NeedsPlace
    }
    val empty = body.isBlank() && linkUrl == null && placeName == null && photoFile == null && voiceFile == null
    return if (empty) DraftProblem.Empty else null
}
