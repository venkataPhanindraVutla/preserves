package app.jar.home

import app.jar.account.Msg
import app.jar.account.Notice
import app.jar.circle.HomeCache
import app.jar.jar.HomeJar
import app.jar.jar.JarRepository
import app.jar.note.JarKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeState(
    val jars: List<HomeJar> = emptyList(),
    /** The pager opens here: the first jar waiting for a note, else the first. */
    val firstPage: Int = 0,
    /** No signal: the jars are the last ones seen. */
    val offline: Boolean = false,
    val loading: Boolean = true,
    val error: Notice? = null,
)

class HomeModel(private val jars: JarRepository, private val cache: HomeCache, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() = run { load() }

    fun leave(id: String) = run { jars.leave(id); load() }

    fun rename(id: String, name: String?) = run { jars.rename(id, name); load() }

    private suspend fun load() {
        val list = try {
            jars.mine()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No signal: the last jars seen, with a quiet notice; an error only when nothing is cached.
            val cached = cache.homeJars() ?: throw e
            show(cached, offline = true)
            return
        }
        cache.saveHomeJars(list)
        show(list, offline = false)
    }

    private fun show(list: List<HomeJar>, offline: Boolean) {
        val kindOrder = JarKind.entries
        val sorted = list.sortedWith(
            compareBy<HomeJar> { it.myDropped }.thenBy { it.nextOpening }.thenBy { kindOrder.indexOf(it.kind) },
        )
        _state.value = _state.value.copy(
            jars = sorted, firstPage = sorted.indexOfFirst { !it.myDropped }.coerceAtLeast(0), offline = offline,
        )
    }

    private fun run(block: suspend () -> Unit) {
        _state.value = _state.value.copy(loading = true, error = null)
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = Notice(Msg.SOMETHING_WRONG))
            } finally {
                _state.value = _state.value.copy(loading = false)
            }
        }
    }
}
