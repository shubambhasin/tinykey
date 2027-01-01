// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VoiceCommandTest {
    @Test fun `a command is recognized however the recognizer punctuates it`() {
        assertEquals(VoiceCommand.NEW_LINE, VoiceCommand.of("New line."))
        assertEquals(VoiceCommand.NEW_LINE, VoiceCommand.of(" new line "))
        assertEquals(VoiceCommand.NEW_PARAGRAPH, VoiceCommand.of("New paragraph!"))
        assertEquals(VoiceCommand.DELETE_THAT, VoiceCommand.of("Delete that."))
        assertEquals(VoiceCommand.DELETE_THAT, VoiceCommand.of("scratch that"))
        assertEquals(VoiceCommand.STOP_LISTENING, VoiceCommand.of("Stop listening."))
    }

    @Test fun `Hindi commands are recognized`() {
        assertEquals(VoiceCommand.NEW_LINE, VoiceCommand.of("नई लाइन।"))
        assertEquals(VoiceCommand.DELETE_THAT, VoiceCommand.of("मिटा दो"))
    }

    @Test fun `a command inside a sentence is ordinary dictation`() {
        assertNull(VoiceCommand.of("Start a new line of work."))
        assertNull(VoiceCommand.of("Please delete that file."))
        assertNull(VoiceCommand.of(""))
    }
}
