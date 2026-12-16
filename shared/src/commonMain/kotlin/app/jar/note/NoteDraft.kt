package app.jar.note

import kotlin.concurrent.Volatile
import kotlin.time.Instant
import kotlinx.serialization.Serializable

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
    /** Changed while it was waiting: an earlier try may have reached the server with the old words, which then have to be changed there. */
    val edited: Boolean = false,
) {
    /** What the person put in it, whichever jar it is for. */
    internal val content get() = listOf(body, linkUrl, placeName, lat, lng, photoFile, voiceFile)
}

/** The waiting memory open in the composer, which is not sent from under the person changing it. */
object OpenDraft { @Volatile var id: String? = null }

enum class DraftProblem { Empty, TooLong, BadLink, NeedsPlace }

/** The longest a memory's words can be, in any jar; the same number as in the database's jar_kinds. */
const val MAX_BODY = 10000

// The database counts code points; a surrogate pair is one character.
internal fun String.charCount() = count { !it.isLowSurrogate() }

private val httpLink = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)

/** Mirrors note_valid in the database (paths aside: files are named by the client at upload). */
fun NoteDraft.problem(): DraftProblem? {
    if (body.charCount() > MAX_BODY) return DraftProblem.TooLong
    if (linkUrl != null && (linkUrl.charCount() > 2000 || !httpLink.matches(linkUrl))) return DraftProblem.BadLink
    if (placeName != null || lat != null || lng != null) {
        val whole = !placeName.isNullOrBlank() && placeName.charCount() <= 200 &&
            lat != null && lat in -90.0..90.0 && lng != null && lng in -180.0..180.0
        if (!whole) return DraftProblem.NeedsPlace
    }
    val empty = body.isBlank() && linkUrl == null && placeName == null && photoFile == null && voiceFile == null
    return if (empty) DraftProblem.Empty else null
}
