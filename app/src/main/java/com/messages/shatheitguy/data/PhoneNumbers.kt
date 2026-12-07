package com.messages.shatheitguy.data

/** Pure helpers for phone numbers and addresses (no Android calls, so they're unit-tested). */
object PhoneNumbers {
    /** Keeps digits and a leading +; "00" in front becomes "+". Emails and names (alphanumeric senders) stay as they are. */
    fun normalize(raw: String): String {
        val s = raw.trim()
        if (s.isEmpty()) return s
        if (isEmail(s) || s.any { it.isLetter() }) return s
        val plus = s.startsWith("+")
        val digits = s.filter { it.isDigit() }
        if (plus) return "+$digits"
        if (digits.startsWith("00") && digits.length > 6) return "+" + digits.drop(2)
        return digits
    }

    fun isEmail(s: String) = '@' in s && '.' in s.substringAfter('@')

    /** Senders like "AMAZON" or "BANK-OTP" can't receive replies. */
    fun canReply(address: String): Boolean {
        val s = address.trim()
        if (s.isEmpty()) return false
        if (isEmail(s)) return true
        return s.none { it.isLetter() } && s.count { it.isDigit() } >= 3
    }

    /**
     * Same person? Compares the last 9 digits when both numbers are long enough, so "+44 7700 900123",
     * "07700900123" and "447700900123" all match. Short codes and names must match exactly.
     */
    fun same(a: String, b: String): Boolean {
        val x = normalize(a)
        val y = normalize(b)
        if (x.equals(y, ignoreCase = true)) return true
        val dx = x.filter { it.isDigit() }
        val dy = y.filter { it.isDigit() }
        if (dx.length < 7 || dy.length < 7 || x.any { it.isLetter() } || y.any { it.isLetter() }) return false
        val n = minOf(9, dx.length, dy.length)
        return dx.takeLast(n) == dy.takeLast(n)
    }

    /** A stable key for a set of recipients, independent of order and formatting. */
    fun key(addresses: Collection<String>): String =
        addresses.map { normalize(it).let { n -> n.filter { c -> c.isDigit() }.takeLast(9).ifEmpty { n.lowercase() } } }
            .distinct().sorted().joinToString(",")

    /** Splits "123, 456; 789" (as found in sms: links) into separate recipients. */
    fun splitRecipients(raw: String): List<String> =
        raw.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** Letters for an avatar: "Jane Appleseed" → "JA". Null for numbers (a person glyph is drawn instead). */
    fun initials(name: String): String? {
        val words = name.trim().split(Regex("\\s+")).filter { w -> w.firstOrNull()?.isLetter() == true }
        if (words.isEmpty()) return null
        val first = words.first().first().uppercaseChar()
        val last = if (words.size > 1) words.last().first().uppercaseChar().toString() else ""
        return "$first$last"
    }
}
