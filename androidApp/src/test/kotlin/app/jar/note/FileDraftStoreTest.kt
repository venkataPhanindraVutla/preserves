package app.jar.note

import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Instant

class FileDraftStoreTest {
    private val dir = kotlin.io.path.createTempDirectory("drafts").toFile()
    private val draft = NoteDraft("d1", "j1", JarKind.Beauty, Instant.fromEpochSeconds(100), body = "rain", photoFile = "d1/photo.jpg")

    @Test
    fun survivesNewInstance() = runBlocking {
        File(dir, "d1").mkdirs()
        File(dir, "d1/photo.jpg").writeBytes(byteArrayOf(1, 2, 3))
        FileDraftStore(dir).save(draft)
        val again = FileDraftStore(dir)
        assertEquals(listOf(draft), again.all())
        assertContentEquals(byteArrayOf(1, 2, 3), again.readFile("d1/photo.jpg"))
    }

    @Test
    fun removeDeletesTheFolder() = runBlocking {
        val store = FileDraftStore(dir)
        File(dir, "d1").mkdirs()
        File(dir, "d1/photo.jpg").writeBytes(byteArrayOf(1))
        store.save(draft)
        store.remove("d1")
        assertEquals(emptyList(), store.all())
        assertFalse(File(dir, "d1").exists())
    }

    @Test
    fun brokenDraftIsSkippedNotFatal() = runBlocking {
        val store = FileDraftStore(dir)
        store.save(draft)
        File(dir, "bad").mkdirs()
        File(dir, "bad/draft.json").writeText("{nope")
        assertEquals(listOf(draft), store.all())
    }

    @Test
    fun deletesSurviveANewInstanceApartFromTheDrafts() = runBlocking {
        val jar = app.jar.jar.Jar("j1", null, JarKind.Beauty, Visibility.Private, name = "Goa")
        val d = NoteDelete(EditableNote("n1", "j1", Instant.fromEpochSeconds(100), photoPath = "u1/n1/photo.jpg"), jar, "u1")
        FileDraftStore(dir).apply { save(draft); saveDelete(d); saveDelete(d.copy(note = d.note.copy(id = "n2", createdAt = Instant.fromEpochSeconds(50)))) }
        val again = FileDraftStore(dir)
        assertEquals(listOf("n2", "n1"), again.deletes().map { it.note.id }); assertEquals(d, again.deletes().last())
        assertEquals(listOf(draft), again.all())
        again.saveDelete(d.copy(refused = true)); assertEquals(2, again.deletes().size)
        again.removeDelete("n1"); assertEquals(listOf("n2"), FileDraftStore(dir).deletes().map { it.note.id })
        again.clear(); assertEquals(emptyList(), again.deletes())
    }

    @Test
    fun readFileStaysInsideTheStore() = runBlocking {
        File(dir.parentFile, "secret.txt").writeText("x")
        val r = runCatching { FileDraftStore(dir).readFile("../secret.txt") }
        assertFalse(r.isSuccess)
    }

    @Test
    fun clearRemovesEverything() = runBlocking {
        val store = FileDraftStore(dir)
        File(dir, "d1").mkdirs()
        File(dir, "d1/photo.jpg").writeBytes(byteArrayOf(1))
        File(dir, "loose").mkdirs() // media of a sheet that was never saved
        store.save(draft)
        store.clear()
        assertEquals(emptyList(), store.all())
        assertEquals(0, dir.listFiles().orEmpty().size)
    }
}
