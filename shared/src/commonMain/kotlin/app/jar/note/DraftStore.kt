package app.jar.note

/** Local, offline storage for drafts. Never sent to the server as-is. */
interface DraftStore {
    suspend fun save(d: NoteDraft)
    suspend fun all(): List<NoteDraft>
    /** Removes the draft and its photo and voice files. */
    suspend fun remove(id: String)
    suspend fun readFile(name: String): ByteArray
}
