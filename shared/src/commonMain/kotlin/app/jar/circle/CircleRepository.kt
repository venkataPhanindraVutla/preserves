package app.jar.circle

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.datetime.LocalTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface CircleRepository {
    suspend fun mine(): List<Circle>
    suspend fun create(name: String): Circle
    suspend fun join(code: String): JoinResult
    suspend fun leave(id: String)
    suspend fun members(id: String): List<Member>
    /** How many people are in each of my circles, by circle id. */
    suspend fun counts(): Map<String, Int>
    suspend fun setReminder(id: String, weekday: Int, time: LocalTime)
    /** The four below are maker only: [NotMaker] otherwise. */
    suspend fun rename(id: String, name: String)
    suspend fun removeMember(id: String, userId: String)
    suspend fun newCode(id: String): String
    /** Also [CircleHasNotes] while any of its jars holds a note. */
    suspend fun delete(id: String)
}

private suspend fun <T> manage(block: suspend () -> T): T = try {
    block()
} catch (e: RestException) {
    val m = e.message.orEmpty()
    throw when {
        "not_maker" in m -> NotMaker()
        "has_notes" in m -> CircleHasNotes()
        else -> e
    }
}

@Serializable
internal class UserIdRow(@SerialName("user_id") val userId: String)

@Serializable
private class CircleIdRow(@SerialName("circle_id") val circleId: String)

/** Profiles of the given users (RLS only shows circle- and jar-mates). */
internal suspend fun SupabaseClient.profilesOf(ids: List<String>): List<Member> =
    if (ids.isEmpty()) emptyList()
    else from("profiles").select { filter { isIn("id", ids) } }.decodeList<Member>()

class SupabaseCircleRepository(private val supabase: SupabaseClient, private val ready: suspend () -> Unit = {}) : CircleRepository {
    /** [supabase], once a request from it goes out as the person signed in. */
    private suspend fun client(): SupabaseClient { ready(); return supabase }
    private suspend fun db() = client().postgrest

    override suspend fun mine() = client().from("circles").select().decodeList<Circle>()

    override suspend fun create(name: String) =
        db().rpc("create_circle", buildJsonObject { put("p_name", name.trim()) }).decodeAs<Circle>()

    override suspend fun join(code: String) =
        when (val r = db().rpc("join_circle", buildJsonObject { put("p_code", code.trim()) }).decodeAs<String>()) {
            "joined" -> JoinResult.Joined
            "already_member" -> JoinResult.AlreadyMember
            "not_found" -> JoinResult.NotFound
            "too_many_tries" -> JoinResult.TooManyTries
            else -> error("unknown join_circle result: $r")
        }

    override suspend fun leave(id: String) {
        db().rpc("leave_circle", buildJsonObject { put("p_circle_id", id) })
    }

    override suspend fun members(id: String): List<Member> {
        val ids = client().from("circle_members").select { filter { eq("circle_id", id) } }
            .decodeList<UserIdRow>().map { it.userId }
        return client().profilesOf(ids)
    }

    // One row per person per circle I am in (RLS hides the rest).
    override suspend fun counts() = client().from("circle_members").select(Columns.list("circle_id"))
        .decodeList<CircleIdRow>().groupingBy { it.circleId }.eachCount()

    override suspend fun setReminder(id: String, weekday: Int, time: LocalTime) {
        db().rpc("set_reminder", buildJsonObject {
            put("p_circle_id", id); put("p_weekday", weekday); put("p_time", time.toString())
        })
    }

    override suspend fun rename(id: String, name: String) = manage {
        db().rpc("rename_circle", buildJsonObject { put("p_circle", id); put("p_name", name.trim()) })
        Unit
    }

    override suspend fun removeMember(id: String, userId: String) = manage {
        db().rpc("remove_circle_member", buildJsonObject { put("p_circle", id); put("p_user", userId) })
        Unit
    }

    override suspend fun newCode(id: String) = manage {
        db().rpc("new_circle_code", buildJsonObject { put("p_circle", id) }).decodeAs<String>()
    }

    override suspend fun delete(id: String) = manage {
        db().rpc("delete_circle", buildJsonObject { put("p_circle", id) })
        Unit
    }
}
