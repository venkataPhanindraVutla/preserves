package app.jar.note

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.storage
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

interface NoteRepository {
    /** Upserts, so a retried upload overwrites its own earlier attempt. */
    suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray)
    suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?): DropResult
    /** The caller's notes still inside their 24-hour edit window. */
    suspend fun editable(jarId: String): List<EditableNote>
    /** False when no row changed: the note has sealed (its 24 hours are up). */
    suspend fun update(n: EditableNote): Boolean
    /** Removes the note's photo and voice files, then the note. */
    suspend fun delete(n: EditableNote)
    suspend fun removeMedia(bucket: String, path: String)
    /** The signed-in user's id, for storage paths. */
    fun userId(): String
}

private fun JsonObjectBuilder.putOrNull(key: String, v: String?) = put(key, v?.let { JsonPrimitive(it) } ?: JsonNull)
private fun JsonObjectBuilder.putOrNull(key: String, v: Double?) = put(key, v?.let { JsonPrimitive(it) } ?: JsonNull)

class SupabaseNoteRepository(private val client: SupabaseClient, private val clock: Clock = Clock.System) : NoteRepository {
    override suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray) {
        client.storage.from(bucket).upload(path, bytes) { upsert = true }
    }

    // writtenAt goes as ISO-8601 UTC; the server accepts it only if recent and in the past.
    override suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?): DropResult {
        val r = client.postgrest.rpc("drop_note", buildJsonObject {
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

    override suspend fun editable(jarId: String) = client.from("notes").select {
        filter {
            eq("jar_id", jarId)
            eq("author_id", userId())
            gt("created_at", (clock.now() - 24.hours).toString())
        }
    }.decodeList<EditableNote>()

    // Only the columns the database lets an author change. RLS skips a sealed note silently, so count the rows back.
    override suspend fun update(n: EditableNote): Boolean =
        client.from("notes").update(buildJsonObject {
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

    // Files first: storage allows it only while the note is inside its 24 hours, as the row delete does.
    override suspend fun delete(n: EditableNote) {
        n.photoPath?.let { removeMedia("photos", it) }
        n.voicePath?.let { removeMedia("voice", it) }
        client.from("notes").delete { filter { eq("id", n.id) } }
    }

    override suspend fun removeMedia(bucket: String, path: String) {
        client.storage.from(bucket).delete(path)
    }

    override fun userId() = client.auth.currentUserOrNull()?.id ?: error("not signed in")
}
