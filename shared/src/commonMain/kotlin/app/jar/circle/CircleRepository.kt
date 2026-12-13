package app.jar.circle

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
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
    suspend fun setReminder(id: String, weekday: Int, time: LocalTime)
}

@Serializable
internal class UserIdRow(@SerialName("user_id") val userId: String)

/** Profiles of the given users (RLS only shows circle- and jar-mates). */
internal suspend fun SupabaseClient.profilesOf(ids: List<String>): List<Member> =
    if (ids.isEmpty()) emptyList()
    else from("profiles").select { filter { isIn("id", ids) } }.decodeList<Member>()

class SupabaseCircleRepository(private val client: SupabaseClient) : CircleRepository {
    private val db get() = client.postgrest

    override suspend fun mine() = client.from("circles").select().decodeList<Circle>()

    override suspend fun create(name: String) =
        db.rpc("create_circle", buildJsonObject { put("p_name", name.trim()) }).decodeAs<Circle>()

    override suspend fun join(code: String) =
        when (val r = db.rpc("join_circle", buildJsonObject { put("p_code", code.trim()) }).decodeAs<String>()) {
            "joined" -> JoinResult.Joined
            "already_member" -> JoinResult.AlreadyMember
            "not_found" -> JoinResult.NotFound
            "too_many_tries" -> JoinResult.TooManyTries
            else -> error("unknown join_circle result: $r")
        }

    override suspend fun leave(id: String) {
        db.rpc("leave_circle", buildJsonObject { put("p_circle_id", id) })
    }

    override suspend fun members(id: String): List<Member> {
        val ids = client.from("circle_members").select { filter { eq("circle_id", id) } }
            .decodeList<UserIdRow>().map { it.userId }
        return client.profilesOf(ids)
    }

    override suspend fun setReminder(id: String, weekday: Int, time: LocalTime) {
        db.rpc("set_reminder", buildJsonObject {
            put("p_circle_id", id); put("p_weekday", weekday); put("p_time", time.toString())
        })
    }
}
