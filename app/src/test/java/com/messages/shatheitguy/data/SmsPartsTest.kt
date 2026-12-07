package com.messages.shatheitguy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsPartsTest {
    @Test fun plainTextIsGsm7() {
        val c = SmsParts.count("Hello there!")
        assertEquals(SmsParts.Encoding.Gsm7, c.encoding)
        assertEquals(1, c.parts)
        assertEquals(148, c.remaining)
    }

    @Test fun exactly160FitsOnePart() {
        assertEquals(1, SmsParts.count("a".repeat(160)).parts)
        assertEquals(0, SmsParts.count("a".repeat(160)).remaining)
        assertEquals(2, SmsParts.count("a".repeat(161)).parts)
        assertEquals(2, SmsParts.count("a".repeat(306)).parts)
        assertEquals(3, SmsParts.count("a".repeat(307)).parts)
    }

    @Test fun extensionCharactersCountTwice() {
        val c = SmsParts.count("€".repeat(80))
        assertEquals(SmsParts.Encoding.Gsm7, c.encoding)
        assertEquals(160, c.units)
        assertEquals(1, c.parts)
        assertEquals(2, SmsParts.count("{" + "a".repeat(159)).parts)
    }

    @Test fun emojiSwitchesToUcs2() {
        val c = SmsParts.count("Hi 😀")
        assertEquals(SmsParts.Encoding.Ucs2, c.encoding)
        assertEquals(5, c.units) // the emoji is two UTF-16 units
        assertEquals(65, c.remaining)
        assertEquals(1, SmsParts.count("ж".repeat(70)).parts)
        assertEquals(2, SmsParts.count("ж".repeat(71)).parts)
        assertEquals(3, SmsParts.count("ж".repeat(135)).parts)
    }

    @Test fun gsmAccentsStayGsm() {
        assertTrue(SmsParts.isGsm7("Café über Ñoño à 5£"))
        assertFalse(SmsParts.isGsm7("naïve")) // ï isn't in the GSM alphabet
    }

    @Test fun labelOnlyWhenNearlyFull() {
        assertNull(SmsParts.label("short"))
        assertNull(SmsParts.label(""))
        assertEquals("10/1", SmsParts.label("a".repeat(150)))
        assertEquals("6/1", SmsParts.label("a".repeat(154))) // still one SMS
        assertEquals("145/2", SmsParts.label("a".repeat(161))) // 2 × 153 − 161
    }
}
