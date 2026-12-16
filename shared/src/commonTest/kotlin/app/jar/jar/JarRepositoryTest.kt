package app.jar.jar

import app.jar.MockSupabase
import app.jar.json
import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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
        assertEquals(Jar("j1", null, JarKind.OutOfContext, Visibility.Duo, "ABC234"), jar)
    }

    @Test
    fun createDuoSendsFriend() = runTest {
        val mock = MockSupabase { _, _ -> json(duoJson) }
        val repo = SupabaseJarRepository(mock.client)
        val jar = repo.createDuo(JarKind.OutOfContext, "friend-1", "Us two", "id-1")
        repo.createDuo(JarKind.OutOfContext, null, "Someday", "id-2")
        val (withFriend, without) = mock.calls.map { it.second }
        assertTrue("\"p_friend\":\"friend-1\"" in withFriend)
        assertTrue("\"p_kind\":\"out_of_context\"" in withFriend)
        assertTrue("\"p_name\":\"Us two\"" in withFriend)
        assertFalse("p_friend" in without)
        assertTrue("\"p_id\":\"id-1\"" in withFriend)
        assertEquals("https://venkataphanindravutla.github.io/preserves/p/?j=ABC234", jar.inviteLink)
    }

    @Test
    fun createSendsTheGroupAndName() = runTest {
        val mock = MockSupabase { _, _ -> json("""{"id":"j3","circle_id":null,"kind_key":"songs","visibility":"private","name":"Mine"}""") }
        val repo = SupabaseJarRepository(mock.client)
        repo.create("c1", JarKind.Songs, Visibility.Circle, "Ours", "id-1")
        val mine = repo.create(null, JarKind.Songs, Visibility.Private, "Mine", "id-2")
        assertEquals("""{"p_circle_id":"c1","p_kind":"songs","p_visibility":"circle","p_name":"Ours","p_id":"id-1"}""", mock.calls[0].second)
        assertEquals("""{"p_circle_id":null,"p_kind":"songs","p_visibility":"private","p_name":"Mine","p_id":"id-2"}""", mock.calls[1].second)
        assertEquals(Jar("j3", null, JarKind.Songs, Visibility.Private, name = "Mine"), mine)
    }

    @Test
    fun streaksReadNoteCounts() = runTest {
        val row = """"user_id":"u1","display_name":"Asha","avatar":"a","dropped_this_week":true"""
        // A database from before the count must not break the list.
        val mock = MockSupabase { _, _ -> json("[{$row,\"notes\":3},{$row}]") }
        assertEquals(listOf(3, 0), SupabaseJarRepository(mock.client).streaks("j1").map { it.notes })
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

class JarManageRepositoryTest {
    @Test
    fun mineDecodesHomeJars() = runTest {
        val mock = MockSupabase { _, _ ->
            json("""[{"id":"j1","circle_id":null,"circle_name":null,"kind_key":"songs","visibility":"duo","name":"Ours","code":"ABC234","created_by":"u1","member_count":2,"dropped_count":1,"my_dropped":false,"next_opening":"2027-06-30T14:30:00Z","partner_name":"Priya","my_last_note":null,"sealed_count":3}]""")
        }
        val j = SupabaseJarRepository(mock.client).mine().single()
        assertEquals("/rest/v1/rpc/my_jars", mock.calls.single().first)
        assertEquals("Priya", j.partnerName)
        assertEquals(3, j.sealedCount)
        assertEquals(JarKind.Songs, j.toJar().kind)
        assertEquals("Ours", j.toJar().name)
    }

    @Test
    fun openingsAreNewestFirst() = runTest {
        val mock = MockSupabase { _, _ ->
            json("""[{"jar_id":"j1","opened_at":"2026-12-31T14:30:00+00:00","notes":12},{"jar_id":"j1","opened_at":"2027-12-31T14:30:00+00:00","notes":30}]""")
        }
        val got = SupabaseJarRepository(mock.client).openings()
        assertEquals("/rest/v1/rpc/my_openings", mock.calls.single().first)
        assertEquals(listOf(30, 12), got.map { it.notes })
        assertEquals(kotlin.time.Instant.parse("2026-12-31T20:00:00+05:30"), got.last().openedAt)
    }

    @Test
    fun leaveAndRenameSendKeys() = runTest {
        val mock = MockSupabase { _, _ -> json("null") }
        val repo = SupabaseJarRepository(mock.client)
        repo.leave("j1"); repo.rename("j1", "  Trip "); repo.rename("j1", " ")
        assertEquals(listOf("/rest/v1/rpc/leave_jar", "/rest/v1/rpc/rename_jar", "/rest/v1/rpc/rename_jar"), mock.calls.map { it.first })
        assertEquals("""{"p_jar":"j1"}""", mock.calls[0].second)
        assertEquals("""{"p_jar":"j1","p_name":"Trip"}""", mock.calls[1].second)
        assertEquals("""{"p_jar":"j1","p_name":null}""", mock.calls[2].second)
    }

    @Test
    fun renameMapsNotMaker() = runTest {
        val mock = MockSupabase { _, _ -> json("""{"code":"P0001","message":"not_maker"}""", io.ktor.http.HttpStatusCode.BadRequest) }
        assertFailsWith<app.jar.circle.NotMaker> { SupabaseJarRepository(mock.client).rename("j1", "x") }
    }
}
