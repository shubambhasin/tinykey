// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import helium314.keyboard.latin.utils.offersHindiByDefault
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HindiDefaultTest {
    private fun locales(vararg tags: String) = tags.map(Locale::forLanguageTag)

    @Test fun `phones set to Hindi or to India get the Hindi keyboard without asking`() {
        assertTrue(offersHindiByDefault(locales("hi")))
        assertTrue(offersHindiByDefault(locales("en-IN")))
        assertTrue(offersHindiByDefault(locales("en-US", "mr-IN")))
    }

    @Test fun `other phones do not`() {
        assertFalse(offersHindiByDefault(locales("en-US")))
        assertFalse(offersHindiByDefault(locales("de-DE", "fr-FR")))
        assertFalse(offersHindiByDefault(emptyList()))
    }
}
