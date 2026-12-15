package app.jar

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.jar.account.AuthRepository
import app.jar.account.KeyValueStore
import app.jar.account.Profile
import app.jar.circle.Circle
import app.jar.circle.CircleRepository
import app.jar.circle.HomeCache
import app.jar.circle.JoinResult
import app.jar.circle.Member
import app.jar.jar.Jar
import app.jar.jar.JarJoinResult
import app.jar.jar.JarRepository
import app.jar.jar.JarSummary
import app.jar.jar.Streak
import app.jar.note.DraftStore
import app.jar.note.DropResult
import app.jar.note.EditableNote
import app.jar.note.JarKind
import app.jar.note.NoteDraft
import app.jar.note.NoteRepository
import app.jar.note.Visibility
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import kotlin.test.assertEquals

private fun offline(): Nothing = throw IOException("no signal")

private class Store : KeyValueStore {
    val map = mutableMapOf<String, String>()
    override fun get(key: String) = map[key]
    override fun put(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

/** Signed in as u1 with a stored session, and no signal. */
private class OfflineAuth : AuthRepository {
    override val signedInUserId = MutableStateFlow<String?>("u1")
    override suspend fun awaitLoaded() {}
    override suspend fun sendEmailCode(email: String) = offline()
    override suspend fun verifyEmailCode(email: String, code: String) = offline()
    override suspend fun signInWithGoogleIdToken(idToken: String, rawNonce: String) = offline()
    override suspend fun signOut() = offline()
    override suspend fun myProfile(): Profile = offline()
    override suspend fun updateProfile(p: Profile) = offline()
    override suspend fun deleteAccount() = offline()
}

private object NoCircles : CircleRepository {
    override suspend fun mine(): List<Circle> = offline()
    override suspend fun create(name: String): Circle = offline()
    override suspend fun join(code: String): JoinResult = offline()
    override suspend fun leave(id: String) = offline()
    override suspend fun members(id: String): List<Member> = offline()
    override suspend fun setReminder(id: String, weekday: Int, time: LocalTime) = offline()
    override suspend fun rename(id: String, name: String) = offline()
    override suspend fun removeMember(id: String, userId: String) = offline()
    override suspend fun newCode(id: String): String = offline()
    override suspend fun delete(id: String) = offline()
}

private class NoJars : JarRepository {
    var asked = 0
    override suspend fun jars(circleId: String): List<Jar> = offline()
    override suspend fun jar(id: String): Jar { asked++; offline() }
    override suspend fun duos(): List<Jar> = offline()
    override suspend fun create(circleId: String, kind: JarKind, visibility: Visibility): Jar = offline()
    override suspend fun createDuo(kind: JarKind, friendId: String?): Jar = offline()
    override suspend fun join(code: String): JarJoinResult = offline()
    override suspend fun members(jarId: String): List<Member> = offline()
    override suspend fun summary(jarId: String): JarSummary = offline()
    override suspend fun streaks(jarId: String): List<Streak> = offline()
    override suspend fun mine(): List<app.jar.jar.HomeJar> = offline()
    override suspend fun leave(jarId: String) = offline()
    override suspend fun rename(jarId: String, name: String?) = offline()
}

private object NoNotes : NoteRepository {
    override suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray) = offline()
    override suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?): DropResult = offline()
    override suspend fun editable(jarId: String): List<EditableNote> = offline()
    override suspend fun update(n: EditableNote): Boolean = offline()
    override suspend fun delete(n: EditableNote) = offline()
    override suspend fun removeMedia(bucket: String, path: String) = offline()
    override fun userId() = "u1"
}

private object NoDrafts : DraftStore {
    override suspend fun save(d: NoteDraft) {}
    override suspend fun all() = emptyList<NoteDraft>()
    override suspend fun remove(id: String) {}
    override suspend fun readFile(name: String) = ByteArray(0)
    override suspend fun clear() {}
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppOfflineTest {
    @get:Rule val rule = createComposeRule()
    private val duo = Jar("d1", null, JarKind.Letters, Visibility.Duo, "XY34ZW")
    private val circle = Circle("c1", "Home", "AB12CD", 7, LocalTime(18, 0))
    private val jars = NoJars()

    /** A launch with no signal that a reminder tap opens on [jarId]. */
    private fun launch(jarId: String?, cached: Boolean) {
        val store = Store()
        store.put("profile.cache", Json.encodeToString(Profile.serializer(), Profile("u1", "Asha")))
        if (cached) HomeCache(store, "u1").apply {
            saveHome(listOf(circle), listOf(duo))
            saveHomeJars(listOf(app.jar.jar.HomeJar("d1", null, null, JarKind.Letters, Visibility.Duo, code = "XY34ZW", memberCount = 1, droppedCount = 0, myDropped = false, nextOpening = kotlin.time.Instant.fromEpochSeconds(1_800_000_000))))
        }
        val graph = AppGraph(
            auth = OfflineAuth(), store = store, googleIdToken = { null },
            circles = NoCircles, jars = jars, notes = NoNotes, drafts = NoDrafts, share = {},
            openJar = MutableStateFlow(jarId),
        )
        rule.setContent { App(graph) }
        rule.waitForIdle()
    }

    @Test
    fun homeShowsLastSeenJarsOffline() {
        launch(null, cached = true)
        rule.onNodeWithText("Write to yourself in six months").assertExists()
        rule.onNodeWithText("Something went wrong. Try again.").assertDoesNotExist()
    }

    @Test
    fun jarOpensOfflineFromCache() {
        launch("d1", cached = true)
        rule.onNodeWithText("Drop this week's note").assertExists()
    }

    @Test
    fun jarWithNothingCachedShowsRetry() {
        launch("zz", cached = false)
        rule.onNodeWithText("Couldn't open this jar.").assertExists()
        val before = jars.asked
        rule.onNodeWithText("Try again").performClick()
        rule.waitForIdle()
        assertEquals(before + 1, jars.asked)
    }
}
