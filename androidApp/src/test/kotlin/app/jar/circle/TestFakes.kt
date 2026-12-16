package app.jar.circle

import app.jar.jar.Jar
import app.jar.jar.JarJoinResult
import app.jar.jar.JarRepository
import app.jar.jar.Streak
import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.datetime.LocalTime

class StubCircles : CircleRepository {
    var circles = listOf<Circle>()
    var deleteError: Exception? = null
    val joined = mutableListOf<String>()
    override suspend fun mine() = circles
    override suspend fun create(name: String) = Circle("c1", name, "CODE", 7, LocalTime(18, 0))
    override suspend fun join(code: String): JoinResult { joined += code; return JoinResult.Joined }
    override suspend fun leave(id: String) {}
    var membersOf = mapOf<String, List<Member>>()
    override suspend fun members(id: String) = membersOf[id].orEmpty()
    override suspend fun counts() = membersOf.mapValues { it.value.size }
    override suspend fun setReminder(id: String, weekday: Int, time: LocalTime) {}
    override suspend fun rename(id: String, name: String) {}
    override suspend fun removeMember(id: String, userId: String) {}
    var newCodes = 0
    override suspend fun newCode(id: String): String { newCodes++; return "CODE" }
    override suspend fun delete(id: String) { deleteError?.let { throw it } }
}

class StubJars : JarRepository {
    val created = mutableListOf<String>()
    var fails = false
    override suspend fun jar(id: String) = error("unused")
    override suspend fun duos() = emptyList<Jar>()
    override suspend fun create(circleId: String?, kind: JarKind, visibility: Visibility, name: String, id: String): Jar {
        if (fails) error("refused")
        created += "$circleId/${kind.key}/${visibility.key}/$name"
        return Jar("j1", circleId, kind, visibility, name = name)
    }
    override suspend fun createDuo(kind: JarKind, friendId: String?, name: String, id: String): Jar {
        created += "duo/${kind.key}/$friendId/$name"
        return Jar("j2", null, kind, Visibility.Duo, code = "ABC123")
    }
    override suspend fun join(code: String) = JarJoinResult.Joined
    override suspend fun members(jarId: String) = emptyList<Member>()
    override suspend fun summary(jarId: String) = error("unused")
    override suspend fun streaks(jarId: String) = emptyList<Streak>()
    override suspend fun mine() = emptyList<app.jar.jar.HomeJar>()
    override suspend fun openings() = emptyList<app.jar.jar.Opening>()
    override suspend fun leave(jarId: String) {}
    override suspend fun rename(jarId: String, name: String?) {}
}
