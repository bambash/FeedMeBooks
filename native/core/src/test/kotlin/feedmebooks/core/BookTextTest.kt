package feedmebooks.core

import kotlin.test.Test
import kotlin.test.assertEquals

class BookTextTest {
    private val book = BookText.build(
        listOf(
            Section("title.xhtml", listOf("  The   Book ", "")),
            Section("empty.xhtml", emptyList()),
            Section("ch1.xhtml", listOf("It was a bright cold day.", "Winston’s chin was nuzzled — café-au-lait!")),
        ),
    )

    @Test
    fun `normalizes whitespace and skips empty paragraphs`() {
        assertEquals("The Book\nIt was a bright cold day.\nWinston’s chin was nuzzled — café-au-lait!\n", book.text)
        assertEquals(3, book.paragraphs.size)
        assertEquals(1, book.paragraphs[2].paragraphIndex)
    }

    @Test
    fun `tokens are lowercase without diacritics and keep apostrophes`() {
        assertEquals(
            listOf("the", "book", "it", "was", "a", "bright", "cold", "day", "winston's", "chin", "was", "nuzzled", "cafe", "au", "lait"),
            book.words.map { it.norm },
        )
        val w = book.words.first { it.norm == "bright" }
        assertEquals("bright", book.text.substring(w.charStart, w.charEnd))
    }

    @Test
    fun `maps offsets to words, paragraphs and sections`() {
        val offset = book.text.indexOf("cold")
        assertEquals("cold", book.words[book.wordIndexAt(offset)].norm)
        assertEquals("bright", book.words[book.wordIndexAt(book.text.indexOf(" bright"))].norm)
        assertEquals(ParagraphRef(2, 0, 9, 34), book.paragraphAt(offset))
        assertEquals(2, book.progressionOf(offset).first)
    }

    @Test
    fun `progression round-trips within a section`() {
        val offset = book.text.indexOf("chin")
        val (section, progression) = book.progressionOf(offset)
        assertEquals(offset, book.charOffsetOf(section, progression))
    }

    @Test
    fun `resolve refines a coarse position with a snippet`() {
        val target = book.text.indexOf("was nuzzled")
        assertEquals(target, book.resolve(2, 0.0, "was  Nuzzled"))
        assertEquals(book.text.indexOf("was a bright"), book.resolve(2, 0.0, "was"))
        assertEquals(book.charOffsetOf(2, 0.5), book.resolve(2, 0.5, "not in the book"))
    }

    @Test
    fun `finds a selected snippet, telling repeated phrases apart by what comes before`() {
        val text = BookText.build(
            listOf(
                Section("front.xhtml", listOf("Title")),
                Section(
                    "ch.xhtml",
                    listOf(
                        "He said yes. She left the room.",
                        "He said yes. They stayed until the very end",
                    ),
                ),
            ),
        )
        val first = text.text.indexOf("He said yes")
        val second = text.text.lastIndexOf("He said yes")
        // Nearest to the estimate when nothing else tells them apart.
        assertEquals(first, text.find(1, 0.0, "He said yes"))
        assertEquals(second, text.find(1, 1.0, "He said yes"))
        // The text before the selection wins over the estimate.
        assertEquals(second, text.find(1, 0.0, "He said yes.", before = "She left the room."))
        assertEquals(first, text.find(1, 1.0, "He said", before = "Title"))
        // Selections spanning paragraphs, and the last words of the last section, are found.
        assertEquals(text.text.indexOf("left"), text.find(1, 0.0, "left the room.\nHe said yes."))
        assertEquals(text.text.indexOf("very end"), text.find(1, 0.0, "very end"))
        // A long selection with text that isn't in the book is placed by its opening words.
        assertEquals(second, text.find(1, 0.0, "He said yes. They stayed until the very [note 1] end"))
        assertEquals(null, text.find(1, 0.0, "not in the book"))
        assertEquals(null, text.find(1, 0.0, "  "))
        assertEquals(null, text.find(0, 0.0, "He said yes"))
    }

    @Test
    fun `finds the sentence around an offset`() {
        val text = BookText.build(
            listOf(
                Section(
                    "ch.xhtml",
                    listOf(
                        "Dalinar hiked up the rubble. Kholinar had been . . . storm it, Kholinar was . . . a grand city. \"Stop!\" she said. It ended…",
                        "Unite them.",
                    ),
                ),
            ),
        )
        fun sentence(of: String) = text.sentenceAt(text.text.indexOf(of)).let { text.text.substring(it.first, it.last + 1) }
        assertEquals("Dalinar hiked up the rubble.", sentence("rubble"))
        assertEquals("Kholinar had been . . . storm it, Kholinar was . . . a grand city.", sentence("storm it"))
        assertEquals("\"Stop!\" she said.", sentence("she said"))
        assertEquals("It ended…", sentence("ended"))
        assertEquals("Unite them.", sentence("Unite"))
    }

    @Test
    fun `a title before a name does not end the sentence`() {
        val text = BookText.build(
            listOf(
                Section(
                    "ch.xhtml",
                    listOf(
                        "Mr. Bennet was among the earliest of those who waited on Mr. Bingley. He had always intended to visit him.",
                        "She asked Dr. Lydgate about St. Botolph's. \"Thanks, hon. Now go,\" said Mrs. Vincy on the 1st. Then it rained.",
                    ),
                ),
            ),
        )
        fun sentence(of: String) = text.sentenceAt(text.text.indexOf(of)).let { text.text.substring(it.first, it.last + 1) }
        assertEquals("Mr. Bennet was among the earliest of those who waited on Mr. Bingley.", sentence("Mr. Bennet"))
        assertEquals("Mr. Bennet was among the earliest of those who waited on Mr. Bingley.", sentence("Bingley"))
        assertEquals("He had always intended to visit him.", sentence("He had"))
        assertEquals("She asked Dr. Lydgate about St. Botolph's.", sentence("Lydgate"))
        // The same letters as an ordinary word, or as the end of a longer one, still end a sentence.
        assertEquals("\"Thanks, hon.", sentence("Thanks"))
        assertEquals("Now go,\" said Mrs. Vincy on the 1st.", sentence("Vincy"))
        assertEquals("Then it rained.", sentence("rained"))
    }
}
