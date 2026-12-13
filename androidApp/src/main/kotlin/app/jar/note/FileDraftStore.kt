package app.jar.note

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * `{root}/{id}/draft.json` plus the draft's photo and voice files in the same folder, so everything survives
 * process death. A file name is relative to [root], e.g. `{id}/photo.jpg`.
 */
class FileDraftStore(private val root: File) : DraftStore {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun save(d: NoteDraft) = withContext(Dispatchers.IO) {
        val dir = File(root, d.id).apply { mkdirs() }
        // Write beside, then rename: a crash mid-write leaves the old draft, not a broken one.
        val tmp = File(dir, "draft.json.tmp").apply { writeText(json.encodeToString(NoteDraft.serializer(), d)) }
        check(tmp.renameTo(File(dir, "draft.json"))) { "could not save draft" }
    }

    override suspend fun all(): List<NoteDraft> = withContext(Dispatchers.IO) {
        root.listFiles { f -> f.isDirectory }.orEmpty().mapNotNull { dir ->
            // A folder with media but no draft yet (or a damaged file) is skipped, never fatal.
            runCatching { json.decodeFromString(NoteDraft.serializer(), File(dir, "draft.json").readText()) }.getOrNull()
        }.sortedBy { it.writtenAt }
    }

    override suspend fun remove(id: String) {
        withContext(Dispatchers.IO) { inside(File(root, id)).deleteRecursively() }
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) { root.deleteRecursively() }
    }

    override suspend fun readFile(name: String): ByteArray = withContext(Dispatchers.IO) { inside(File(root, name)).readBytes() }

    /** The folder media is written to before the draft is saved. */
    fun folder(id: String) = inside(File(root, id)).apply { mkdirs() }

    /** The file a draft's [name] points to, if it is one of ours (an edit's server path is not). */
    fun file(name: String) = inside(File(root, name))

    companion object {
        fun at(context: android.content.Context) = FileDraftStore(File(context.filesDir, "drafts"))
    }

    private fun inside(f: File): File {
        require(f.canonicalPath.startsWith(root.canonicalPath + File.separator)) { "outside the draft store" }
        return f
    }
}
