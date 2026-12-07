package com.messages.shatheitguy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumbersTest {
    @Test fun normalizeStripsFormatting() {
        assertEquals("+15551234567", PhoneNumbers.normalize("+1 (555) 123-4567"))
        assertEquals("5551234567", PhoneNumbers.normalize("555.123.4567"))
        assertEquals("+447700900123", PhoneNumbers.normalize("0044 7700 900123"))
        assertEquals("AMAZON", PhoneNumbers.normalize(" AMAZON "))
        assertEquals("me@example.com", PhoneNumbers.normalize("me@example.com"))
    }

    @Test fun sameNumberAcrossFormats() {
        assertTrue(PhoneNumbers.same("+44 7700 900123", "07700900123"))
        assertTrue(PhoneNumbers.same("+1 555 123 4567", "(555) 123-4567"))
        assertFalse(PhoneNumbers.same("+1 555 123 4567", "+1 555 123 4568"))
        assertFalse(PhoneNumbers.same("12345", "112345"))
        assertTrue(PhoneNumbers.same("bank", "BANK"))
    }

    @Test fun keyIgnoresOrderAndFormatting() {
        assertEquals(
            PhoneNumbers.key(listOf("+1 555 123 4567", "07700900123")),
            PhoneNumbers.key(listOf("+447700900123", "555-123-4567")),
        )
    }

    @Test fun replyability() {
        assertTrue(PhoneNumbers.canReply("+15551234567"))
        assertTrue(PhoneNumbers.canReply("72345"))
        assertFalse(PhoneNumbers.canReply("AMAZON"))
        assertFalse(PhoneNumbers.canReply("VM-HDFCBK"))
    }

    @Test fun splitAndInitials() {
        assertEquals(listOf("123", "456", "789"), PhoneNumbers.splitRecipients("123, 456;789,123"))
        assertEquals("JA", PhoneNumbers.initials("Jane Appleseed"))
        assertEquals("J", PhoneNumbers.initials("jane"))
        assertEquals("JS", PhoneNumbers.initials("Jane Q. Smith"))
        assertNull(PhoneNumbers.initials("+1 555 1234"))
    }
}
