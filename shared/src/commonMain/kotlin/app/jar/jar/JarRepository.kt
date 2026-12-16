package app.jar.jar

import app.jar.circle.Member
import app.jar.circle.NotMaker
import app.jar.circle.UserIdRow
import app.jar.circle.profilesOf
import app.jar.note.JarKind
import app.jar.note.Visibility
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface JarRepository {
    suspend fun jar(id: String): Jar
    /** The caller's duo jars, which belong to no circle. */
    suspend fun duos(): List<Jar>
    /**
     * A new jar with this [id], made on the phone: sent again (the first answer was lost) it returns the jar already made.
     * [visibility] is Private, with no [circleId], or Circle. A blank [name] is no name.
     */
    suspend fun create(circleId: String?, kind: JarKind, visibility: Visibility, name: String, id: String): Jar
    /** As [create], for two people; nobody has joined yet when [friendId] is null. */
    suspend fun createDuo(kind: JarKind, friendId: String?, name: String, id: String): Jar
    suspend fun join(code: String): JarJoinResult
    suspend fun members(jarId: String): List<Member>
    suspend fun summary(jarId: String): JarSummary
    suspend fun streaks(jarId: String): List<Streak>
    /** Every jar I am in, for Home. */
    suspend fun mine(): List<HomeJar>
    /** Every opening there has been of the jars I am in, newest first. */
    suspend fun openings(): List<Opening>
    suspend fun leave(jarId: String)
    /** Maker only; null or blank clears the name. */
    suspend fun rename(jarId: String, name: String?)
}

class SupabaseJarRepository(private val supabase: SupabaseClient, private val ready: suspend () -> Unit = {}) : JarRepository {
    /** [supabase], once a request from it goes out as the person signed in. */
    private suspend fun client(): SupabaseClient { ready(); return supabase }
    private suspend fun db() = client().postgrest

    override suspend fun jar(id: String) = client().from("jars").select { filter { eq("id", id) } }.decodeSingle<Jar>()

    override suspend fun duos() =
        client().from("jars").select { filter { eq("visibility", Visibility.Duo.key) } }.decodeList<Jar>()

    override suspend fun create(circleId: String?, kind: JarKind, visibility: Visibility, name: String, id: String) =
        db().rpc("create_jar", buildJsonObject {
            put("p_circle_id", circleId); put("p_kind", kind.key); put("p_visibility", visibility.key); put("p_name", name); put("p_id", id)
        }).decodeAs<Jar>()

    // p_friend is left out when nobody is picked: the function's default is null.
    override suspend fun createDuo(kind: JarKind, friendId: String?, name: String, id: String) =
        db().rpc("create_duo", buildJsonObject {
            put("p_kind", kind.key); put("p_name", name); put("p_id", id)
            if (friendId != null) put("p_friend", friendId)
        }).decodeAs<Jar>()

    override suspend fun join(code: String) =
        when (val r = db().rpc("join_jar", buildJsonObject { put("p_code", code.trim()) }).decodeAs<String>()) {
            "joined" -> JarJoinResult.Joined
            "already_member" -> JarJoinResult.AlreadyMember
            "not_found" -> JarJoinResult.NotFound
            "full" -> JarJoinResult.Full
            "too_many_tries" -> JarJoinResult.TooManyTries
            else -> error("unknown join_jar result: $r")
        }

    override suspend fun members(jarId: String): List<Member> {
        val ids = client().from("jar_members").select { filter { eq("jar_id", jarId) } }
            .decodeList<UserIdRow>().map { it.userId }
        return client().profilesOf(ids)
    }

    // A table function comes back as a one-row array.
    override suspend fun summary(jarId: String) =
        db().rpc("jar_summary", buildJsonObject { put("p_jar_id", jarId) }).decodeList<JarSummary>().first()

    override suspend fun streaks(jarId: String) =
        db().rpc("jar_streaks", buildJsonObject { put("p_jar_id", jarId) }).decodeList<Streak>()

    override suspend fun mine() = db().rpc("my_jars").decodeList<HomeJar>()

    override suspend fun openings() = db().rpc("my_openings").decodeList<Opening>().sortedByDescending { it.openedAt }

    override suspend fun leave(jarId: String) {
        db().rpc("leave_jar", buildJsonObject { put("p_jar", jarId) })
    }

    override suspend fun rename(jarId: String, name: String?) {
        try {
            db().rpc("rename_jar", buildJsonObject { put("p_jar", jarId); put("p_name", name?.trim()?.ifEmpty { null }) })
        } catch (e: RestException) {
            throw if (e.message.orEmpty().contains("not_maker")) NotMaker() else e
        }
    }
}
