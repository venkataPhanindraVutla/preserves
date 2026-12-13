package app.jar.jar

import app.jar.MockSupabase
import app.jar.json
import app.jar.note.JarKind
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JarRepositoryTest {
    @Test
    fun joinMapsResults() = runTest {
        val cases = mapOf(
            "joined" to JarJoinResult.Joined, "already_member" to JarJoinResult.AlreadyMember,
            "not_found" to JarJoinResult.NotFound, "full" to JarJoinResult.Full,
            "too_many_tries" to JarJoinResult.TooManyTries,
        )
        for ((wire, expected) in cases) {
            val mock = MockSupabase { _, _ -> json("\"$wire\"") }
            assertEquals(expected, SupabaseJarRepository(mock.client).join("ABC234"), wire)
            assertEquals("/rest/v1/rpc/join_jar", mock.calls.single().first)
        }
    }

    private val duoJson = """{"id":"j1","circle_id":null,"kind_key":"out_of_context","visibility":"duo","code":"ABC234"}"""

    @Test
    fun jarByIdDecodesRow() = runTest {
        val mock = MockSupabase { _, _ -> json("[$duoJson]") }
        val jar = SupabaseJarRepository(mock.client).jar("j1")
        assertEquals(Jar("j1", null, JarKind.OutOfContext, app.jar.note.Visibility.Duo, "ABC234"), jar)
    }

    @Test
    fun createDuoSendsFriend() = runTest {
        val mock = MockSupabase { _, _ -> json(duoJson) }
        val repo = SupabaseJarRepository(mock.client)
        val jar = repo.createDuo(JarKind.OutOfContext, "friend-1")
        repo.createDuo(JarKind.OutOfContext, null)
        val (withFriend, without) = mock.calls.map { it.second }
        assertTrue("\"p_friend\":\"friend-1\"" in withFriend)
        assertTrue("\"p_kind\":\"out_of_context\"" in withFriend)
        assertFalse("p_friend" in without)
        assertEquals("app.jar://duo/ABC234", jar.inviteLink)
    }

    @Test
    fun summaryReadsTheSingleRow() = runTest {
        val mock = MockSupabase { _, _ ->
            json("""[{"my_notes":2,"total_notes":5,"my_weeks":1,"dropped_this_week":true,"next_opening":"2027-06-30T14:30:00Z"}]""")
        }
        val s = SupabaseJarRepository(mock.client).summary("j1")
        assertEquals(5, s.totalNotes)
        assertTrue(s.droppedThisWeek)
    }
}
