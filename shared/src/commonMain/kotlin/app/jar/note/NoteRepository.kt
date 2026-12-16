package app.jar.note

import app.jar.circle.profilesOf
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The note's 24 hours are up or its jar has opened, so nothing can change it. */
class NoteSealed : Exception("note sealed")

interface NoteRepository {
    /** Upserts, so a retried upload overwrites its own earlier attempt. */
    suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray)
    suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?): DropResult
    /** The caller's notes still inside their 24-hour edit window, in a jar that has not opened them. */
    suspend fun editable(jarId: String): List<EditableNote>
    /** False when no row changed: the note has sealed (its 24 hours are up). */
    suspend fun update(n: EditableNote): Boolean
    /**
     * Removes the note, then its photo and voice files as far as that works; a note that is gone already is done too.
     * Throws [NoteSealed] when it can't be removed any more: its 24 hours are up, or its author is out of the jar.
     */
    suspend fun delete(n: EditableNote)
    suspend fun removeMedia(bucket: String, path: String)
    /** The notes of [jarId] that opened at [openedAt], oldest first, with their authors' names and characters (null when a profile is missing). */
    suspend fun opened(jarId: String, openedAt: Instant): List<OpenedNote>
    /** A file from the "photos" or "voice" bucket. */
    suspend fun media(bucket: String, path: String): ByteArray
    /** The signed-in user's id, for storage paths. */
    fun userId(): String
}

private fun JsonObjectBuilder.putOrNull(key: String, v: String?) = put(key, v?.let { JsonPrimitive(it) } ?: JsonNull)
private fun JsonObjectBuilder.putOrNull(key: String, v: Double?) = put(key, v?.let { JsonPrimitive(it) } ?: JsonNull)

class SupabaseNoteRepository(private val supabase: SupabaseClient, private val clock: Clock = Clock.System, private val ready: suspend () -> Unit = {}) : NoteRepository {
    /** [supabase], once a request from it goes out as the person signed in. */
    private suspend fun client(): SupabaseClient { ready(); return supabase }

    override suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray) {
        client().storage.from(bucket).upload(path, bytes) { upsert = true }
    }

    // writtenAt goes as ISO-8601 UTC; the server accepts it only if recent and in the past.
    override suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?): DropResult {
        val r = client().postgrest.rpc("drop_note", buildJsonObject {
            put("p_id", d.id)
            put("p_jar_id", d.jarId)
            put("p_written_at", d.writtenAt.toString())
            putOrNull("p_body", d.body.ifBlank { null })
            putOrNull("p_link_url", d.linkUrl)
            putOrNull("p_place_name", d.placeName)
            putOrNull("p_lat", d.lat)
            putOrNull("p_lng", d.lng)
            putOrNull("p_photo_path", photoPath)
            putOrNull("p_voice_path", voicePath)
        }).decodeAs<String>()
        return when (r) {
            "dropped" -> DropResult.Dropped
            "already_dropped" -> DropResult.AlreadyDropped
            "not_member" -> DropResult.NotMember
            "not_started" -> DropResult.NotStarted
            "invalid" -> DropResult.Invalid
            else -> error("unknown drop_note result: $r")
        }
    }

    override suspend fun editable(jarId: String) = client().from("notes").select {
        filter {
            eq("jar_id", jarId)
            eq("author_id", userId())
            gt("created_at", (clock.now() - 24.hours).toString())
            gt("opens_at", clock.now().toString())
        }
    }.decodeList<EditableNote>()

    // Only the columns the database lets an author change. RLS skips a sealed note silently, so count the rows back.
    override suspend fun update(n: EditableNote): Boolean =
        client().from("notes").update(buildJsonObject {
            putOrNull("body", n.body)
            putOrNull("link_url", n.linkUrl)
            putOrNull("place_name", n.placeName)
            putOrNull("lat", n.lat)
            putOrNull("lng", n.lng)
            putOrNull("photo_path", n.photoPath)
            putOrNull("voice_path", n.voicePath)
        }) {
            select(Columns.list("id"))
            filter { eq("id", n.id) }
        }.decodeList<JsonObject>().isNotEmpty()

    // The note first, so a failure never leaves it without its files; once it is gone, storage lets its author remove them.
    override suspend fun delete(n: EditableNote) {
        // As in update: a note it may not touch is skipped without a word, and so is one an earlier try removed.
        val gone = client().from("notes").delete { select(Columns.list("id")); filter { eq("id", n.id) } }.decodeList<JsonObject>()
        if (gone.isEmpty()) {
            suspend fun canSee(table: String, id: String) = client().from(table).select(Columns.list("id")) { filter { eq("id", id) } }.decodeList<JsonObject>().isNotEmpty()
            // Past its time even its author can't see whether it is there. The margin is for a phone whose clock is behind.
            if (clock.now() + 5.minutes >= n.createdAt + 24.hours) throw NoteSealed()
            check(!canSee("notes", n.id)) { "the note is still there" }
            if (!canSee("jars", n.jarId)) throw NoteSealed() // out of the jar, where it stays for the others
        }
        for ((bucket, path) in listOf("photos" to n.photoPath, "voice" to n.voicePath)) try {
            path?.let { removeMedia(bucket, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) { /* the note is gone; nobody can reach a file left behind */ }
    }

    override suspend fun removeMedia(bucket: String, path: String) {
        client().storage.from(bucket).delete(path)
    }

    // author_id points at auth.users, so the names come from a second query. Row security already limits both queries.
    override suspend fun opened(jarId: String, openedAt: Instant): List<OpenedNote> {
        val notes = client().from("notes").select {
            filter { eq("jar_id", jarId); eq("opens_at", openedAt.toString()) }
            order("created_at", Order.ASCENDING)
            order("id", Order.ASCENDING)
        }.decodeList<OpenedNote>()
        // A failed profile query must not lose the notes: they show as "A friend".
        val people = try {
            client().profilesOf(notes.map { it.authorId }.distinct()).associateBy { it.userId }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyMap()
        }
        return notes.map { n -> people[n.authorId].let { n.copy(authorName = it?.displayName, authorAvatar = it?.avatar) } }
    }

    override suspend fun media(bucket: String, path: String): ByteArray = client().storage.from(bucket).downloadAuthenticated(path)

    override fun userId() = supabase.auth.currentUserOrNull()?.id ?: error("not signed in")
}
