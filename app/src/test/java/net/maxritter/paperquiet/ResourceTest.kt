package net.maxritter.paperquiet

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.w3c.dom.Element

// Local JVM tests use the same strings as Android, including argument positions.
abstract class WithAppStrings {
    @Before
    fun loadEnglish() {
        Words.lookup = english::getValue
    }

    companion object {
        internal fun catalog(qualifier: String): Map<Int, String> {
            val doc =
                DocumentBuilderFactory.newInstance()
                    .newDocumentBuilder()
                    .parse(File("src/main/res/values" + qualifier + "/strings.xml"))
            val strings = doc.getElementsByTagName("string")
            return (0 until strings.length).associate { i ->
                val node = strings.item(i) as Element
                val id = R.string::class.java.getField(node.getAttribute("name")).getInt(null)
                id to
                    node.textContent
                        .removeSurrounding("\"")
                        .replace("\\'", "'")
                        .replace("\\n", "\n")
            }
        }

        val english by lazy { catalog("") }
    }
}

class ResourceTest : WithAppStrings() {
    @Test
    fun germanHasTheSameFormattingAndExactKeyParity() {
        val de = catalog("-de")
        assertEquals(english.keys, de.keys)
        val format = Regex("%[0-9]+\\\$s")
        for ((id, en) in english) assertEquals(
            en,
            format.findAll(en).map { it.value }.sorted().toList(),
            format.findAll(de.getValue(id)).map { it.value }.sorted().toList(),
        )
        try {
            Words.lookup = de::getValue
            assertEquals("Beim Endlosscrollen", AppGray.DoomScroll.label)
            assertEquals("Buch", Stock.Book.displayName)
            assertEquals("Links", HomeAlign.Left.label)
            assertEquals("Zentriert", HomeAlign.Center.label)
            assertEquals("Fokus", Section.Focus.title)
        } finally {
            loadEnglish()
        }
    }
}
