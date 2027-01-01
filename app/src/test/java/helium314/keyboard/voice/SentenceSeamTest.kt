// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import kotlin.test.Test
import kotlin.test.assertEquals

class SentenceSeamTest {
    private fun words(text: String) = text.split(' ').map { VoiceWord(it, joinsPrevious = false) }
    private fun commit(text: String) = VoiceEvent.Commit(words(text))
    private fun partial(text: String) = VoiceEvent.Partial(words(text))
    private fun textOf(event: VoiceEvent) = when (event) {
        is VoiceEvent.Commit -> TinyAsr.textOf(event.words)
        is VoiceEvent.Partial -> TinyAsr.textOf(event.words)
    }

    @Test fun `a sentence closed mid-thought loses its dots and the next word its capital`() {
        val seam = SentenceSeam()
        assertEquals("we went to the market", textOf(seam.close(listOf(commit("we went to the market..."))).single()))
        assertEquals("and bought", textOf(seam.continueWith(listOf(partial("And bought"))).single()))
        assertEquals("and bought two mangoes.", textOf(seam.continueWith(listOf(commit("And bought two mangoes."))).single()))
    }

    @Test fun `only the first final words after a close are changed`() {
        val seam = SentenceSeam()
        seam.close(listOf(commit("we went…")))
        seam.continueWith(listOf(commit("And then home.")))
        assertEquals("Then we slept.", textOf(seam.continueWith(listOf(commit("Then we slept."))).single()))
        assertEquals("After that", textOf(seam.continueWith(listOf(partial("After that"))).single()))
    }

    @Test fun `a close that ends a sentence leaves the next capital alone`() {
        val seam = SentenceSeam()
        assertEquals("That is all.", textOf(seam.close(listOf(commit("That is all."))).single()))
        assertEquals("Now the next", textOf(seam.continueWith(listOf(partial("Now the next"))).single()))
    }

    @Test fun `the pronoun I and words in capitals keep their capitals`() {
        for (start in listOf("I think so", "I'm sure", "NASA said")) {
            val seam = SentenceSeam()
            seam.close(listOf(commit("and then...")))
            assertEquals(start, textOf(seam.continueWith(listOf(commit(start))).single()))
        }
    }

    @Test fun `nothing changes when no sentence was closed`() {
        val seam = SentenceSeam()
        assertEquals("Hello there...", textOf(seam.continueWith(listOf(commit("Hello there..."))).single()))
    }

    @Test fun `a close with no final words still joins what follows`() {
        val seam = SentenceSeam()
        assertEquals(emptyList(), seam.close(emptyList()))
        assertEquals("and so on", textOf(seam.continueWith(listOf(commit("And so on"))).single()))
    }

    @Test fun `Hindi text passes through unchanged but for the dots`() {
        val seam = SentenceSeam()
        assertEquals("आज मौसम", textOf(seam.close(listOf(commit("आज मौसम..."))).single()))
        assertEquals("बहुत अच्छा है।", textOf(seam.continueWith(listOf(commit("बहुत अच्छा है।"))).single()))
    }
}
