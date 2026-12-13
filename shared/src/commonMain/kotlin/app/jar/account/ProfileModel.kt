package app.jar.account

import app.jar.note.DraftStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ProfileState(
    val profile: Profile? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val error: Notice? = null,
)

/** First run and the profile screen: both save a name and an avatar. [cached] lets the screen open with no signal. */
class ProfileModel(
    private val repo: AuthRepository, private val scope: CoroutineScope, cached: Profile? = null,
    /** Wiped once the account is deleted, after [cancelUpload] stops any upload in flight. */
    private val drafts: DraftStore? = null,
    private val cancelUpload: () -> Unit = {},
) {
    private val _state = MutableStateFlow(ProfileState(cached))
    val state: StateFlow<ProfileState> = _state.asStateFlow()

    init {
        scope.launch {
            try { _state.value = _state.value.copy(profile = repo.myProfile()) } catch (e: CancellationException) { throw e } catch (_: Exception) { /* keep the cached one */ }
        }
    }

    /** [onDone] runs once the server has the new profile. Blank names are ignored. */
    fun save(name: String, avatar: String, onDone: () -> Unit = {}) {
        val id = _state.value.profile?.id ?: repo.signedInUserId.value ?: return
        val clean = name.trim()
        if (clean.isEmpty() || _state.value.saving) return
        _state.value = _state.value.copy(saving = true, saved = false, error = null)
        scope.launch {
            try {
                val p = Profile(id, clean, avatar)
                repo.updateProfile(p)
                _state.value = ProfileState(p, saved = true)
                onDone()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                _state.value = _state.value.copy(saving = false, error = e.notice())
            }
        }
    }

    fun signOut() = run { scope.launch { runCatching { repo.signOut() }.onFailure { fail(it) } } }

    fun deleteAccount() = run {
        scope.launch {
            runCatching { repo.deleteAccount(); cancelUpload(); drafts?.clear() }.onFailure { fail(it) }
        }
    }

    private fun fail(e: Throwable) { if (e is CancellationException) throw e; _state.value = _state.value.copy(error = e.notice()) }
}
