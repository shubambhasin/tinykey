// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith
import org.tinykey.speech.AudioInterrupted
import org.tinykey.speech.AudioSource
import org.tinykey.speech.Interruption
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Voice typing on a real device or emulator, with recorded speech in place of the microphone: the speech library,
 * its models, the language check and the automatic stop, end to end.
 *
 * The clips (src/androidTest/assets, 16 kHz mono 16-bit) are synthetic voices saying:
 * english.pcm  "Hello there. This is a quick test of on device speech recognition. The weather in Bangalore is lovely
 *               today, and I would like to book two tickets to Mumbai for next Friday."
 * hindi.pcm    "नमस्ते, आज बैंगलोर में मौसम बहुत अच्छा है और मुझे अगले शुक्रवार के लिए मुंबई के दो टिकट बुक करने हैं।"
 */
@RunWith(AndroidJUnit4::class)
class VoiceTypingDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val catalog = VoiceCatalog.get(instrumentation.targetContext)
    private val english = catalog.english
    private val hindi = catalog.ofCode("hi")!!

    /** Hindi is a download: the tests that need it are skipped until it is on the device (see TINYKEY.md). */
    private fun assumeHindiIsInstalled() =
        Assume.assumeTrue("the Hindi voice model is not downloaded", VoiceModelFiles(instrumentation.targetContext).isInstalled(hindi))

    /** What one dictation told its listener. */
    private class Heard : VoiceTyping.Listener {
        val text = StringBuilder()
        val corrections = mutableListOf<VoiceLanguage>()
        var partials = 0
        var endedIn: VoiceLanguage? = null
        val ended = CountDownLatch(1)

        override fun onVoiceTypingChanged(isListening: Boolean, language: VoiceLanguage) {
            if (isListening) return
            endedIn = language
            ended.countDown()
        }
        override fun onVoiceLevel(peak: Float) = Unit
        override fun onVoicePartial(text: String, joinsPrevious: Boolean) { if (text.isNotEmpty()) partials++ }
        override fun onVoiceCommit(text: String, joinsPrevious: Boolean) { this.text.append(text).append(' ') }
        override fun onVoiceLanguageCorrected(language: VoiceLanguage) {
            corrections += language
            text.setLength(0)   // what was written so far is withdrawn
        }
    }

    /**
     * Recorded speech, then silence for as long as it is read. The silence comes in real time; the speech as fast
     * as it is read, unless [paced].
     */
    private inner class Recording(asset: String?, private val paced: Boolean = false) : AudioSource {
        private val samples: ShortArray = if (asset == null) ShortArray(0) else {
            val bytes = instrumentation.context.assets.open(asset).use { it.readBytes() }
            ShortArray(bytes.size / 2).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
        }
        private var position = 0
        override val needsMicrophonePermission = false
        override fun open() = Unit
        override fun close() = Unit
        override fun read(chunk: ShortArray): Int {
            if (position >= samples.size) {
                Thread.sleep(100)   // silence in real time, so the automatic stop is timed as it would be
                chunk.fill(0)
                return chunk.size
            }
            if (paced) Thread.sleep(100)
            val count = minOf(chunk.size, samples.size - position)
            samples.copyInto(chunk, 0, position, position + count)
            position += count
            return count
        }
    }

    private fun dictate(
        source: AudioSource, language: VoiceLanguage, alternatives: List<VoiceLanguage> = emptyList(),
        closeSentenceAfterMs: Long? = null,
    ): Heard {
        val heard = Heard()
        val voiceTyping = if (closeSentenceAfterMs == null) VoiceTyping(instrumentation.targetContext, heard) { source }
            else VoiceTyping(instrumentation.targetContext, heard, closeSentenceAfterMs) { source }
        instrumentation.runOnMainSync { voiceTyping.start(language, alternatives) }
        assertTrue(heard.ended.await(90, TimeUnit.SECONDS), "dictation did not end by itself")
        instrumentation.waitForIdleSync()
        return heard
    }

    @Test fun englishSpeechIsWrittenAndDictationStopsByItself() {
        val heard = dictate(Recording("english.pcm"), english)
        val text = heard.text.toString()
        for (word in listOf("weather", "Bangalore", "tickets", "Mumbai", "Friday")) {
            assertTrue(word in text, "\"$word\" is missing from: $text")
        }
        assertTrue(heard.partials > 0, "no live text while speaking")
        assertTrue(heard.corrections.isEmpty())
    }

    /**
     * With sentences closed after a second or two the clip is cut in several places, different ones for each limit;
     * it must come out whole every time. (A word spoken right after a cut was once lost.)
     */
    @Test fun sentencesClosedEarlyLoseNoWordsAndShowNoSeams() {
        for (limit in listOf(600L, 1_000L, 1_500L, 2_000L, 2_500L, 3_500L)) {
            val heard = dictate(Recording("english.pcm", paced = true), english, closeSentenceAfterMs = limit)
            val text = heard.text.toString()
            for (word in listOf("Hello", "quick", "speech", "weather", "Bangalore", "lovely", "tickets", "Mumbai", "Friday")) {
                assertTrue(word in text, "closing after $limit ms, \"$word\" is missing from: $text")
            }
            assertTrue("..." !in text && "…" !in text, "closing after $limit ms, a cut shows in: $text")
            for (word in listOf("weather", "tickets", "Mumbai", "Friday")) {
                assertEquals(1, Regex(word).findAll(text).count(), "closing after $limit ms, \"$word\" is not written once in: $text")
            }
        }
    }

    @Test fun hindiSpokenWithTheEnglishKeyboardIsRedoneInHindi() {
        assumeHindiIsInstalled()
        val heard = dictate(Recording("hindi.pcm"), english, alternatives = listOf(hindi))
        assertEquals(listOf(hindi), heard.corrections)
        assertEquals(hindi, heard.endedIn)
        val text = heard.text.toString()
        for (word in listOf("मौसम", "बहुत", "मुंबई")) assertTrue(word in text, "\"$word\" is missing from: $text")
    }

    @Test fun englishSpokenWithBothKeyboardsStaysEnglish() {
        assumeHindiIsInstalled()
        val heard = dictate(Recording("english.pcm"), english, alternatives = listOf(hindi))
        assertTrue(heard.corrections.isEmpty(), "switched to ${heard.corrections}")
        assertTrue("Mumbai" in heard.text.toString())
    }

    @Test fun dictationAbandonedMidSentenceWritesNothingMore() {
        // The text field went away while speech was still being recognized: whatever was not yet written is
        // dropped, so that it cannot land in the field that has focus next.
        val heard = Heard()
        val voiceTyping = VoiceTyping(instrumentation.targetContext, heard) { Recording("english.pcm", paced = true) }
        instrumentation.runOnMainSync { voiceTyping.start(english, emptyList()) }
        Thread.sleep(2500)   // a couple of seconds into the recording, mid-sentence
        lateinit var writtenBefore: String
        instrumentation.runOnMainSync {
            writtenBefore = heard.text.toString()
            voiceTyping.abandon()
        }
        assertTrue(heard.ended.await(30, TimeUnit.SECONDS), "dictation did not end")
        instrumentation.waitForIdleSync()
        assertEquals(writtenBefore, heard.text.toString())
        assertTrue("Mumbai" !in heard.text.toString())
    }

    @Test fun silenceStopsDictationWithoutWritingAnything() {
        val heard = dictate(Recording(null), english)
        assertEquals("", heard.text.toString().trim())
    }

    @Test fun losingTheMicrophoneEndsDictationCleanly() {
        val taken = object : AudioSource {
            override val needsMicrophonePermission = false
            override fun open() = Unit
            override fun close() = Unit
            override fun read(chunk: ShortArray): Int = throw AudioInterrupted(Interruption.MICROPHONE_TAKEN)
        }
        val heard = dictate(taken, english)
        assertEquals("", heard.text.toString())
    }

    /**
     * Up to 0.5.11 the keyboard kept its models in files/voice. A download found there still counts after the
     * update, and the old folder with its copies of the bundled files is gone.
     */
    @Test fun modelsDownloadedByAnEarlierVersionAreKept() {
        val context = instrumentation.targetContext
        val tamil = catalog.ofCode("ta")!!
        Assume.assumeTrue("Tamil is on this device already", !VoiceModelFiles(context).isInstalled(tamil))
        val old = File(context.filesDir, "voice").apply { mkdirs() }
        File(old, tamil.modelFile).writeText("a model an earlier version downloaded")
        File(old, english.modelFile).writeText("the old copy of the model that comes inside the app")
        File(old, "silero_vad.onnx").writeText("the old copy of the voice detector")
        try {
            val files = VoiceModelFiles(context)
            assertTrue(files.isInstalled(tamil), "the download was lost")
            assertTrue(!files.isBundled(tamil))
            assertTrue(files.isInstalled(english) && files.isBundled(english))
            assertTrue(!old.exists(), "the old folder is still there")
        } finally {
            VoiceModelFiles(context).delete(tamil)
        }
        assertTrue(!VoiceModelFiles(context).isInstalled(tamil))
    }
}
