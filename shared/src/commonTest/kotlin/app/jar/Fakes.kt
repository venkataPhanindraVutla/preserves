package app.jar

import app.jar.account.AuthRepository
import app.jar.account.KeyValueStore
import app.jar.account.Profile
import app.jar.circle.Circle
import app.jar.circle.CircleRepository
import app.jar.circle.JoinResult
import app.jar.circle.Member
import app.jar.jar.HomeJar
import app.jar.jar.Jar
import app.jar.jar.JarJoinResult
import app.jar.jar.JarRepository
import app.jar.jar.JarSummary
import app.jar.jar.Streak
import app.jar.note.DraftStore
import app.jar.note.EditableNote
import app.jar.note.JarKind
import app.jar.note.DropResult
import app.jar.note.NoteDelete
import app.jar.note.NoteDraft
import app.jar.note.NoteRepository
import app.jar.note.Visibility
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalTime
import kotlin.time.Clock
import kotlin.time.Instant

class MapStore : KeyValueStore {
    val map = mutableMapOf<String, String>()
    override fun get(key: String) = map[key]
    override fun put(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

class FakeClock(var t: Instant) : Clock {
    override fun now() = t
}

/** [awaitLoaded] returns at once; a test can set the id afterwards to model a session read after the gate starts. */
class FakeAuth : AuthRepository {
    override val signedInUserId = MutableStateFlow<String?>(null)
    var failProfile: Exception? = null
    var failSend: Exception? = null
    var profile = Profile("u1", "Asha")
    val sentCodes = mutableListOf<String>()
    override suspend fun awaitLoaded() {}
    override suspend fun sendEmailCode(email: String) { failSend?.let { throw it }; sentCodes += email }
    override suspend fun verifyEmailCode(email: String, code: String) { signedInUserId.value = profile.id }
    override suspend fun signInWithGoogleIdToken(idToken: String, rawNonce: String) { signedInUserId.value = profile.id }
    override suspend fun signOut() { signedInUserId.value = null }
    override suspend fun myProfile(): Profile { failProfile?.let { throw it }; return profile }
    override suspend fun updateProfile(p: Profile) { profile = p }
    override suspend fun deleteAccount() { signedInUserId.value = null }
}

class FakeCircles : CircleRepository {
    var circles = listOf<Circle>()
    var joinResult = JoinResult.Joined
    val joined = mutableListOf<String>()
    val left = mutableListOf<String>()
    /** Set to make every read fail, as with no signal. */
    var offline: Exception? = null
    override suspend fun mine() = offline?.let { throw it } ?: circles
    override suspend fun create(name: String) =
        Circle("c${circles.size + 1}", name, "CODE", 7, LocalTime(18, 0)).also { circles = circles + it }
    override suspend fun join(code: String): JoinResult { joined += code; return joinResult }
    override suspend fun leave(id: String) { left += id; circles = circles.filter { it.id != id } }
    var memberList = listOf<Member>()
    /** A group's own people; [memberList] for a group not in here. */
    var membersOf = mapOf<String, List<Member>>()
    override suspend fun members(id: String) = offline?.let { throw it } ?: membersOf[id] ?: memberList
    override suspend fun counts() = offline?.let { throw it } ?: membersOf.mapValues { it.value.size }
    val reminders = mutableListOf<Triple<String, Int, LocalTime>>()
    var reminderFails = false
    override suspend fun setReminder(id: String, weekday: Int, time: LocalTime) {
        if (reminderFails) error("offline")
        reminders += Triple(id, weekday, time)
        circles = circles.map { if (it.id == id) it.copy(reminderWeekday = weekday, reminderTime = time) else it }
    }
    override suspend fun rename(id: String, name: String) {}
    override suspend fun removeMember(id: String, userId: String) {}
    override suspend fun newCode(id: String) = "NEWCODE"
    override suspend fun delete(id: String) { circles = circles.filter { it.id != id } }
}

class FakeJars : JarRepository {
    var duoJars = listOf<Jar>()
    var joinResult = JarJoinResult.Joined
    var members = listOf<Member>()
    var summary = JarSummary(0, 0, 0, false, Instant.fromEpochSeconds(0))
    var streaks = listOf<Streak>()
    val joined = mutableListOf<String>()
    val created = mutableListOf<String>()
    /** The id sent with each try at starting a jar, failed ones too. */
    val ids = mutableListOf<String>()
    var gate: CompletableDeferred<Unit>? = null
    /** Set to make every read fail, as with no signal. */
    var offline: Exception? = null
    override suspend fun jar(id: String) = duoJars.first { it.id == id }
    override suspend fun duos() = offline?.let { throw it } ?: duoJars
    /** Set to make [create] fail. */
    var createFails: Exception? = null
    override suspend fun create(circleId: String?, kind: JarKind, visibility: Visibility, name: String, id: String): Jar {
        ids += id
        createFails?.let { throw it }
        created += "$circleId/${kind.key}/${visibility.key}/$name"
        return Jar("j1", circleId, kind, visibility, name = name.ifEmpty { null })
    }
    override suspend fun createDuo(kind: JarKind, friendId: String?, name: String, id: String): Jar {
        ids += id
        createFails?.let { throw it }
        created += "duo/${kind.key}/$friendId/$name"
        gate?.await()
        return Jar("j2", null, kind, Visibility.Duo, code = "ABC123")
    }
    override suspend fun join(code: String): JarJoinResult { joined += code; return joinResult }
    override suspend fun members(jarId: String) = members
    override suspend fun summary(jarId: String) = offline?.let { throw it } ?: summary
    override suspend fun streaks(jarId: String) = streaks
    var homeJars = listOf<HomeJar>()
    val leftJars = mutableListOf<String>()
    val renamed = mutableListOf<Pair<String, String?>>()
    /** Holds [mine] until completed, to test a slow network. */
    var mineGate: CompletableDeferred<Unit>? = null
    override suspend fun mine(): List<HomeJar> { mineGate?.await(); return offline?.let { throw it } ?: homeJars }
    var past = listOf<app.jar.jar.Opening>()
    override suspend fun openings() = offline?.let { throw it } ?: past
    override suspend fun leave(jarId: String) { leftJars += jarId; homeJars = homeJars.filter { it.id != jarId } }
    override suspend fun rename(jarId: String, name: String?) {
        renamed += jarId to name
        homeJars = homeJars.map { if (it.id == jarId) it.copy(name = name) else it }
    }
}

class FakeDrafts(val log: MutableList<String> = mutableListOf()) : DraftStore {
    val drafts = mutableMapOf<String, NoteDraft>()
    var failSave: Exception? = null
    var gate: CompletableDeferred<Unit>? = null
    var saves = 0
    override suspend fun save(d: NoteDraft) { saves++; gate?.await(); failSave?.let { throw it }; log += "save"; drafts[d.id] = d }
    override suspend fun all() = drafts.values.toList()
    override suspend fun remove(id: String) { drafts.remove(id) }
    override suspend fun readFile(name: String) = ByteArray(0)
    val waiting = linkedMapOf<String, NoteDelete>()
    override suspend fun saveDelete(d: NoteDelete) { waiting[d.note.id] = d }
    override suspend fun deletes() = waiting.values.toList()
    override suspend fun removeDelete(id: String) { waiting.remove(id) }
    override suspend fun clear() { drafts.clear(); waiting.clear() }
}


class FakeNotes : NoteRepository {
    var editable = listOf<EditableNote>()
    val deleted = mutableListOf<String>()
    override suspend fun uploadMedia(path: String, bucket: String, bytes: ByteArray) {}
    override suspend fun drop(d: NoteDraft, photoPath: String?, voicePath: String?) = DropResult.Dropped
    override suspend fun editable(jarId: String) = editable
    override suspend fun update(n: EditableNote) = true
    /** Holds [delete] until completed, to test a slow request. */
    var deleteGate: CompletableDeferred<Unit>? = null
    override suspend fun delete(n: EditableNote) { deleteGate?.await(); deleted += n.id }
    override suspend fun removeMedia(bucket: String, path: String) {}
    /** What [opened] returns, or throws when [openedFails] is set. */
    var opened = listOf<app.jar.note.OpenedNote>()
    var openedFails: Exception? = null
    var openedCalls = 0
    /** Holds [opened] until completed, to test a slow load. */
    var openedGate: CompletableDeferred<Unit>? = null
    override suspend fun opened(jarId: String, openedAt: Instant): List<app.jar.note.OpenedNote> {
        openedCalls++; openedGate?.await(); openedFails?.let { throw it }; return opened
    }
    /** Bytes by "bucket/path"; a path not in here fails, as with no signal. [mediaGates] hold a download until completed. */
    val files = mutableMapOf<String, ByteArray>()
    val mediaGates = mutableMapOf<String, CompletableDeferred<Unit>>()
    val mediaCalls = mutableListOf<String>()
    override suspend fun media(bucket: String, path: String): ByteArray {
        mediaCalls += "$bucket/$path"; mediaGates["$bucket/$path"]?.await()
        return files["$bucket/$path"] ?: error("offline")
    }
    override fun userId() = "u1"
}
