// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoiceCatalogTest {
    // The catalog the app ships; unit tests run in the app module's folder.
    private val catalog = VoiceCatalog(File("src/main/assets/voice/catalog.json").readText())

    private fun codeFor(languageTag: String) = catalog.forKeyboard(Locale.forLanguageTag(languageTag))?.code

    @Test fun `a keyboard language is dictated in the same language`() {
        assertEquals("en", codeFor("en-US"))
        assertEquals("hi", codeFor("hi"))
        assertEquals("ru", codeFor("ru"))
        assertEquals("fr", codeFor("fr-CA"))
    }

    @Test fun `script and region pick the right variant`() {
        assertEquals("zh-Hans", codeFor("zh-CN"))
        assertEquals("zh-Hant", codeFor("zh-TW"))
        assertEquals("uz-Cyrl", codeFor("uz-Cyrl"))
        assertEquals("ar-EG", codeFor("ar-EG"))
        assertEquals("ar", codeFor("ar-SA"))
    }

    @Test fun `languages Android names differently are found`() {
        assertEquals("he", codeFor("iw"))
        assertEquals("id", codeFor("in"))
        assertEquals("no-Bokmål", codeFor("nb"))
    }

    @Test fun `a language without a model has none`() {
        assertNull(codeFor("sw"))
    }

    @Test fun `every language has a download with a checksum from one fixed revision`() {
        for (language in catalog.languages) {
            val download = catalog.download(language)
            assertTrue(download.packedBytes > 1_000_000, language.code)
            assertTrue(Regex("[0-9a-f]{64}").matches(download.sha256), language.code)
            assertTrue(Regex("https://huggingface\\.co/TelegramMessenger/TinyASR/resolve/[0-9a-f]{40}/models/.+\\.gz").matches(download.url), download.url)
        }
    }
}
