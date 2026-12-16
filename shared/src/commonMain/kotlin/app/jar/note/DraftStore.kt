package app.jar.note

/** Local, offline storage for drafts and for deletes the server has not done yet. Never sent to the server as-is. */
interface DraftStore {
    suspend fun save(d: NoteDraft)
    suspend fun all(): List<NoteDraft>
    /** Removes the draft and its photo and voice files. */
    suspend fun remove(id: String)
    suspend fun readFile(name: String): ByteArray
    suspend fun saveDelete(d: NoteDelete)
    suspend fun deletes(): List<NoteDelete>
    suspend fun removeDelete(id: String)
    /** Removes every draft, file and waiting delete (account deleted). */
    suspend fun clear()
}

/** [me]'s drafts. One saved before drafts carried an author is claimed by the first user to load it. */
suspend fun DraftStore.mine(me: String): List<NoteDraft> = all().mapNotNull { d ->
    when (d.authorId) {
        me -> d
        null -> d.copy(authorId = me).also { save(it) }
        else -> null // another account's, waiting for its owner to sign in again
    }
}
