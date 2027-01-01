// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.event

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class HindiTransliteratorTest {
    // The lexicon the app ships; unit tests run in the app module's folder.
    private val transliterator = HindiTransliterator(File("src/main/assets/hi_translit.tsv").readLines().asSequence())

    private fun assertSentence(expected: String, typed: String) =
        assertEquals(expected, typed.split(' ').joinToString(" ") { transliterator.convert(it) })

    @Test fun `everyday sentences come out in Devanagari`() {
        assertSentence("नमस्ते आप कैसे हैं", "namaste aap kaise hain")
        assertSentence("आज मौसम बहुत अच्छा है", "aaj mausam bahut accha hai")
        assertSentence("मुझे घर जाना है", "mujhe ghar jaana hai")
        assertSentence("क्या तुम मेरे साथ चलोगे", "kya tum mere saath chaloge")
        assertSentence("मैं ठीक हूँ शुक्रिया", "main theek hoon shukriya")
    }

    @Test fun `loose spellings of the same word agree`() {
        for (spelling in listOf("accha", "acha", "achha")) assertEquals("अच्छा", transliterator.convert(spelling))
        for (spelling in listOf("nahi", "nahin", "nhi")) assertEquals("नहीं", transliterator.convert(spelling))
        for (spelling in listOf("pyaar", "pyar")) assertEquals("प्यार", transliterator.convert(spelling))
        for (spelling in listOf("paani", "pani")) assertEquals("पानी", transliterator.convert(spelling))
    }

    @Test fun `a carefully spelled word is not replaced by a more common one`() {
        assertEquals("कम", transliterator.convert("kam"))
        assertEquals("काम", transliterator.convert("kaam"))
    }

    @Test fun `aspirated sounds are told apart from a consonant followed by h`() {
        assertEquals("खाना", transliterator.convert("khana"))
        assertEquals("कहा", transliterator.convert("kaha"))
    }

    @Test fun `capital letters and everyday shortcuts are understood`() {
        assertEquals("नमस्ते", transliterator.convert("Namaste"))
        assertEquals("हम", transliterator.convert("hum"))
        assertEquals("क्यों", transliterator.convert("kyu"))
    }

    @Test fun `an unknown word is converted by sound`() {
        assertEquals("टिनिकि", transliterator.convert("tiniki"))
        assertEquals("ज़ोरो", transliterator.convert("zoro"))
    }

    @Test fun `text without letters is left alone`() {
        assertEquals("123", transliterator.convert("123"))
        assertEquals("", transliterator.convert(""))
    }
}
