// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The library answers in JSON (see tinyasr.h); this checks the part of it the keyboard reads. */
class TinyAsrEventsTest {
    private fun parse(json: String) = TinyAsr.parseEvents(json.toByteArray(Charsets.UTF_8))

    @Test fun `final words are a commit`() {
        val events = parse("""[{"type":"commit","words":[{"text":"Hello,","start":0.5,"end":0.9},{"text":"world.","start":1.0,"end":1.4}]}]""")
        val commit = assertIs<VoiceEvent.Commit>(events.single())
        assertEquals("Hello, world.", TinyAsr.textOf(commit.words))
    }

    @Test fun `a partial is its open words followed by its tail`() {
        val events = parse("""[{"type":"partial","open":[{"text":"the","start":0,"end":0.2}],"tail":[{"text":"weather","start":0.2,"end":0.6}]}]""")
        val partial = assertIs<VoiceEvent.Partial>(events.single())
        assertEquals("the weather", TinyAsr.textOf(partial.words))
    }

    @Test fun `end-of-turn markers carry no words and are dropped`() {
        assertTrue(parse("""[{"type":"eou","at":3.1,"p":0.93}]""").isEmpty())
        assertTrue(TinyAsr.parseEvents(null).isEmpty())
    }

    @Test fun `joined words get no space and Hindi text survives`() {
        val events = parse("""[{"type":"commit","words":[{"text":"नमस्ते","start":0,"end":1},{"text":"।","start":1,"end":1,"join":true}]}]""")
        assertEquals("नमस्ते।", TinyAsr.textOf((events.single() as VoiceEvent.Commit).words))
    }
}
