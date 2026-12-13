package app.jar.jar

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.circle.Circle
import app.jar.circle.Member
import app.jar.note.JarKind
import app.jar.note.Visibility
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface Cta {
    data object Create : Cta
    data class CreateWithFriend(val name: String) : Cta
    data object CreateAndInvite : Cta
    data class OpenExisting(val jar: Jar) : Cta
}

data class NewJarState(
    val kind: JarKind,
    val visibility: Visibility,
    val friend: Member? = null,
    val cta: Cta = Cta.Create,
    val created: Jar? = null,
    val creating: Boolean = false,
    val error: Notice? = null,
)

/** [circle] is null when making a duo from outside any circle. Duos never "exist already": a friend can have several. */
class NewJarModel(
    private val circle: Circle?,
    val mates: List<Member>,
    private val existing: List<Jar>,
    private val jars: JarRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(derive(NewJarState(JarKind.entries.first(), if (circle == null) Visibility.Duo else Visibility.Private)))
    val state: StateFlow<NewJarState> = _state.asStateFlow()

    fun pickKind(k: JarKind) = set(_state.value.copy(kind = k))

    fun pickVisibility(v: Visibility) {
        if (circle == null && v != Visibility.Duo) return
        set(_state.value.copy(visibility = v, friend = if (v == Visibility.Duo) _state.value.friend else null))
    }

    fun pickFriend(m: Member?) { if (_state.value.visibility == Visibility.Duo) set(_state.value.copy(friend = m)) }

    fun create() {
        val s = _state.value
        if (s.creating) return
        (s.cta as? Cta.OpenExisting)?.let { _state.value = s.copy(created = it.jar); return }
        _state.value = s.copy(creating = true, error = null)
        scope.launch {
            try {
                val jar = if (s.visibility == Visibility.Duo) jars.createDuo(s.kind, s.friend?.userId)
                else jars.create(circle!!.id, s.kind, s.visibility)
                _state.value = _state.value.copy(created = jar)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            } finally {
                _state.value = _state.value.copy(creating = false)
            }
        }
    }

    private fun set(s: NewJarState) { _state.value = derive(s) }

    private fun derive(s: NewJarState) = s.copy(cta = when {
        s.visibility == Visibility.Duo -> s.friend?.let { Cta.CreateWithFriend(it.displayName) } ?: Cta.CreateAndInvite
        else -> existing.firstOrNull { it.kind == s.kind && it.visibility == s.visibility }?.let { Cta.OpenExisting(it) } ?: Cta.Create
    })
}
