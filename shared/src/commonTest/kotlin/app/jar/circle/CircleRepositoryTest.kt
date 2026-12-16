package app.jar.circle

import app.jar.MockSupabase
import app.jar.json
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class CircleRepositoryTest {
    @Test
    fun joinMapsResults() = runTest {
        val cases = mapOf(
            "joined" to JoinResult.Joined, "already_member" to JoinResult.AlreadyMember,
            "not_found" to JoinResult.NotFound, "too_many_tries" to JoinResult.TooManyTries,
        )
        for ((wire, expected) in cases) {
            val mock = MockSupabase { _, _ -> json("\"$wire\"") }
            assertEquals(expected, SupabaseCircleRepository(mock.client).join(" abc234 "), wire)
            assertEquals("/rest/v1/rpc/join_circle", mock.calls.single().first)
            assertEquals("""{"p_code":"abc234"}""", mock.calls.single().second)
        }
    }

    @Test
    fun manageCallsSendKeys() = runTest {
        val mock = MockSupabase { path, _ -> json(if (path.endsWith("new_circle_code")) "\"ZZ99YY\"" else "null") }
        val repo = SupabaseCircleRepository(mock.client)
        repo.rename("c1", " Home "); repo.removeMember("c1", "u2"); val code = repo.newCode("c1"); repo.delete("c1")
        assertEquals("ZZ99YY", code)
        assertEquals(
            listOf("rename_circle", "remove_circle_member", "new_circle_code", "delete_circle").map { "/rest/v1/rpc/$it" },
            mock.calls.map { it.first },
        )
        assertEquals("""{"p_circle":"c1","p_name":"Home"}""", mock.calls[0].second)
        assertEquals("""{"p_circle":"c1","p_user":"u2"}""", mock.calls[1].second)
        assertEquals("""{"p_circle":"c1"}""", mock.calls[3].second)
    }

    @Test
    fun countsPeoplePerCircleFromOneRequest() = runTest {
        val mock = MockSupabase { _, _ -> json("""[{"circle_id":"c1"},{"circle_id":"c1"},{"circle_id":"c2"}]""") }
        assertEquals(mapOf("c1" to 2, "c2" to 1), SupabaseCircleRepository(mock.client).counts())
        assertEquals("/rest/v1/circle_members", mock.calls.single().first)
    }

    @Test
    fun manageMapsServerErrors() = runTest {
        for ((wire, type) in listOf("not_maker" to NotMaker::class, "has_notes" to CircleHasNotes::class)) {
            val mock = MockSupabase { _, _ -> json("""{"code":"P0001","message":"$wire"}""", io.ktor.http.HttpStatusCode.BadRequest) }
            val e = runCatching { SupabaseCircleRepository(mock.client).delete("c1") }.exceptionOrNull()
            assertEquals(type, e?.let { it::class }, wire)
        }
    }
}
