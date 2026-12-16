package app.jar.jar

import app.jar.account.Notice
import app.jar.circle.Circle
import app.jar.circle.CircleRepository
import app.jar.circle.HomeCache
import app.jar.circle.Member
import app.jar.note.JarKind
import app.jar.note.Visibility
import app.jar.note.failure
import app.jar.seal.Openings
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

const val MAX_JAR_NAME = 40

/** Who a new jar is with. */
@Serializable
sealed interface With {
    @Serializable data class Group(val id: String) : With
    @Serializable data object Friend : With
    @Serializable data object Me : With
}

/** What was filled in, kept when the app is killed. */
@Serializable
data class NewJarForm(
    val name: String = "",
    /** Null until someone is picked, and again when the picked group is gone. */
    val with: With? = null,
    /** The mate picked for "One friend"; null sends a link. */
    val friend: Member? = null,
    val kind: JarKind = JarKind.entries.first(),
    /** The jar's id for each version of this form that was sent: sending the same one again never makes a second jar. */
    val ids: Map<String, String> = emptyMap(),
)

data class NewJarState(
    val form: NewJarForm = NewJarForm(),
    val groups: List<Circle> = emptyList(),
    /** Each group's people by its id, once known. */
    val members: Map<String, List<Member>> = emptyMap(),
    /** Everyone I share a group with: they can be put in a two-person jar straight away. */
    val mates: List<Member> = emptyList(),
    val created: Jar? = null,
    val creating: Boolean = false,
    val error: Notice? = null,
) {
    val name get() = form.name
    val with get() = form.with
    val friend get() = form.friend
    val kind get() = form.kind
    val canStart get() = name.isNotBlank() && with != null && !creating && created == null
}

/** [start] is the group the screen was opened from, picked at first; from Home nobody is. [form] is one filled in earlier. */
class NewJarModel(
    start: Circle?,
    groups: List<Circle>,
    private val me: String,
    private val jars: JarRepository,
    private val circles: CircleRepository,
    private val cache: HomeCache,
    private val scope: CoroutineScope,
    form: NewJarForm = NewJarForm(with = start?.let { With.Group(it.id) }),
    /** These run once a try has ended, even when the screen has gone by then. */
    private val onStarted: (HomeJar) -> Unit = {},
    /** No answer: the jar with this id and name may still have been made. */
    private val onFailed: (id: String, name: String) -> Unit = { _, _ -> },
) {
    private val _state = MutableStateFlow(NewJarState(form))
    val state: StateFlow<NewJarState> = _state.asStateFlow()

    init {
        // The group it was opened from is there from the start, before the list that has it.
        setGroups(if (start == null || groups.any { it.id == start.id }) groups else listOf(start) + groups)
        edit { form } // a picked group that is not read yet stays picked
    }

    private fun edit(f: (NewJarForm) -> NewJarForm) { _state.value = _state.value.let { it.copy(form = f(it.form)) } }

    /**
     * The groups as the app knows them now: one that is gone can't be picked any more. One that arrives late is only listed; the one [started] from this screen is
     * picked, unless someone is already.
     */
    fun setGroups(all: List<Circle>, started: String? = null) {
        val new = all.map { it.id } - _state.value.groups.map { it.id }.toSet()
        _state.value = _state.value.copy(groups = all)
        edit { f -> f.copy(with = f.with.takeIf { it !is With.Group || all.any { g -> g.id == it.id } } ?: started?.takeIf { it in new }?.let { With.Group(it) }) }
        new.forEach { id ->
            cache.members(id)?.let { setMembers(id, it) }
            scope.launch {
                try {
                    setMembers(id, circles.members(id))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) { /* the group is still listed and can be picked, just without its count */ }
            }
        }
    }

    private fun setMembers(id: String, people: List<Member>) {
        val members = _state.value.members + (id to people)
        _state.value = _state.value.copy(members = members, mates = members.values.flatten().filter { it.userId != me }.distinctBy { it.userId })
    }

    /** One line, at most [MAX_JAR_NAME], never ending in half an emoji. */
    fun setName(raw: String) = edit { f ->
        f.copy(name = raw.replace('\n', ' ').take(MAX_JAR_NAME).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it })
    }

    fun pickKind(k: JarKind) = edit { it.copy(kind = k) }

    fun pick(w: With) = edit { it.copy(with = w, friend = it.friend.takeIf { w == With.Friend }) }

    fun pickFriend(m: Member?) = edit { it.copy(with = With.Friend, friend = m) }

    @OptIn(ExperimentalUuidApi::class)
    fun create() {
        val s = _state.value
        val with = s.with
        if (!s.canStart || with == null) return
        val name = s.name.trim()
        val sent = "$with/${s.friend?.userId}/${s.kind.key}/$name"
        val id = s.form.ids[sent] ?: Uuid.random().toString()
        _state.value = s.copy(form = s.form.copy(ids = s.form.ids + (sent to id)), creating = true, error = null)
        scope.launch {
            try {
                val jar = when (with) {
                    is With.Group -> jars.create(with.id, s.kind, Visibility.Circle, name, id)
                    With.Friend -> jars.createDuo(s.kind, s.friend?.userId, name, id)
                    With.Me -> jars.create(null, s.kind, Visibility.Private, name, id)
                }
                onStarted(jar.toHomeJar(_state.value, s.friend))
                _state.value = _state.value.copy(created = jar)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onFailed(id, name)
                _state.value = _state.value.copy(error = e.failure())
            } finally {
                _state.value = _state.value.copy(creating = false)
            }
        }
    }
}

/** The row Home would get for a jar made a moment ago: nobody has added to it, and only [friend] can be in it besides me or my group. */
private fun Jar.toHomeJar(s: NewJarState, friend: Member?) = HomeJar(
    id, circleId, s.groups.firstOrNull { it.id == circleId }?.name, kind, visibility, name, code, createdBy,
    memberCount = if (friend != null) 2 else s.members[circleId]?.size ?: 1, droppedCount = 0, myDropped = false, sealedCount = 0,
    nextOpening = Openings.next(maxOf(Clock.System.now(), Openings.start)), partnerName = friend?.displayName,
    leaveDeletes = circleId == null && friend == null,
)
