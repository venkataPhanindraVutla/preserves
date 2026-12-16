package app.jar.ui

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** People read "group"; "circle" is only a word of the code. */
class WordingTest {
    @Test
    fun noTextSaysCircle() {
        val files = listOf("../shared/src/commonMain/composeResources/values/strings.xml", "src/main/res/values/strings.xml").map(::File)
        val texts = files.flatMap { f -> Regex("<(?:string|item)[^>]*>(.*?)</(?:string|item)>", RegexOption.DOT_MATCHES_ALL).findAll(f.readText()).map { it.groupValues[1] } }
        assertTrue(texts.size > 200, "only ${texts.size} texts were read")
        assertEquals(emptyList(), texts.filter { it.contains("circle", ignoreCase = true) })
    }
}
