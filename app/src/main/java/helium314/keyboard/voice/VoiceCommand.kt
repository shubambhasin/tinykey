// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

/**
 * Things said to the keyboard rather than dictated. A command counts only when it is a whole utterance, said after
 * a pause: "new line" inside a sentence is still written as words.
 */
enum class VoiceCommand(private vararg val phrases: String) {
    NEW_LINE("new line", "next line", "नई लाइन", "नयी लाइन", "न्यू लाइन"),
    NEW_PARAGRAPH("new paragraph", "next paragraph", "नया पैराग्राफ", "न्यू पैराग्राफ"),
    DELETE_THAT("delete that", "scratch that", "undo that", "डिलीट करो", "मिटा दो", "हटा दो"),
    STOP_LISTENING("stop listening", "stop dictation", "सुनना बंद करो");

    companion object {
        /**
         * Two commands worth suggesting to someone dictating in [languageCode], in the words to say; null when
         * that language has no commands yet. (A command has to be said in the language being dictated.)
         */
        fun examplesFor(languageCode: String): Pair<String, String>? = when (languageCode.substringBefore('-')) {
            "en" -> "new line" to "delete that"
            "hi" -> "नई लाइन" to "मिटा दो"
            else -> null
        }

        /** The command [utterance] is, or null when it is ordinary dictation. */
        fun of(utterance: String): VoiceCommand? {
            val said = utterance.trim().trimEnd('.', '!', '?', ',', '।').trim().lowercase()
            return entries.firstOrNull { said in it.phrases }
        }
    }
}
