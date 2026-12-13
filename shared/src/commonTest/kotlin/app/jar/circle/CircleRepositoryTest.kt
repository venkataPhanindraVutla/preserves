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
}
