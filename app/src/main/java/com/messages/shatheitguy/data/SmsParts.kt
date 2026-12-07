package com.messages.shatheitguy.data

/**
 * How many SMS a text will be sent as. Plain text uses the GSM 7-bit alphabet (160 characters, or 153 per part
 * when split); anything outside it (emoji, most accents, other scripts) switches the whole message to UCS-2
 * (70 characters, or 67 per part).
 */
object SmsParts {
    private const val BASIC =
        "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ\u001BÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?" +
            "¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
    private const val EXTENSION = "^{}\\[~]|€\u000C"

    private val basic = BASIC.toHashSet()
    private val extension = EXTENSION.toHashSet()

    enum class Encoding { Gsm7, Ucs2 }

    data class Count(
        val encoding: Encoding,
        /** Number of SMS the text will be split into (at least 1). */
        val parts: Int,
        /** Characters (septets for GSM-7, UTF-16 units for UCS-2) left in the last part. */
        val remaining: Int,
        /** Length in the unit of the encoding. */
        val units: Int,
    )

    fun isGsm7(text: CharSequence): Boolean = text.all { it in basic || it in extension }

    fun count(text: CharSequence): Count {
        if (isGsm7(text)) {
            // Characters from the extension table take an escape plus the character: two septets.
            val septets = text.length + text.count { it in extension }
            return split(Encoding.Gsm7, septets, 160, 153)
        }
        return split(Encoding.Ucs2, text.length, 70, 67)
    }

    private fun split(enc: Encoding, units: Int, single: Int, multi: Int): Count {
        if (units <= single) return Count(enc, 1, single - units, units)
        val parts = (units + multi - 1) / multi
        return Count(enc, parts, parts * multi - units, units)
    }

    /** "12/1" style label shown above the send button, or null when there's lots of room left. */
    fun label(text: CharSequence): String? {
        if (text.isEmpty()) return null
        val c = count(text)
        if (c.parts == 1 && c.remaining > 20) return null
        return "${c.remaining}/${c.parts}"
    }
}
