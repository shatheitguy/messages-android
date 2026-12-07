package com.messages.shatheitguy.data

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * A small encoder/decoder for MMS PDUs (OMA MMS 1.2 binary encoding over WSP), just what a texting app needs:
 * build M-Send.req and M-NotifyResp.ind, and read M-Notification.ind, M-Retrieve.conf and M-Send.conf.
 * Pure Kotlin, no Android calls, so it's covered by unit tests.
 */
object MmsPdu {
    // Message types (X-Mms-Message-Type)
    const val SEND_REQ = 0x80
    const val SEND_CONF = 0x81
    const val NOTIFICATION_IND = 0x82
    const val NOTIFYRESP_IND = 0x83
    const val RETRIEVE_CONF = 0x84
    const val ACKNOWLEDGE_IND = 0x85
    const val DELIVERY_IND = 0x86

    // Header fields
    private const val BCC = 0x81
    private const val CC = 0x82
    private const val CONTENT_LOCATION = 0x83
    private const val CONTENT_TYPE = 0x84
    private const val DATE = 0x85
    private const val DELIVERY_REPORT = 0x86
    private const val EXPIRY = 0x88
    private const val FROM = 0x89
    private const val MESSAGE_CLASS = 0x8A
    private const val MESSAGE_ID = 0x8B
    private const val MESSAGE_TYPE = 0x8C
    private const val MMS_VERSION = 0x8D
    private const val MESSAGE_SIZE = 0x8E
    private const val READ_REPORT = 0x90
    private const val REPORT_ALLOWED = 0x91
    private const val RESPONSE_STATUS = 0x92
    private const val STATUS = 0x95
    private const val SUBJECT = 0x96
    private const val TO = 0x97
    private const val TRANSACTION_ID = 0x98

    const val VERSION_1_2 = 0x12
    const val CHARSET_UTF8 = 106
    const val RESPONSE_OK = 0x80
    const val STATUS_RETRIEVED = 0x81

    // WSP part headers
    private const val P_CONTENT_LOCATION = 0x8E
    private const val P_CONTENT_ID = 0xC0
    private const val P_CONTENT_DISPOSITION = 0xAE
    private const val P_CONTENT_DISPOSITION2 = 0xC5

    // WSP well-known parameters (already with the high bit)
    private const val Q_CHARSET = 0x81
    private const val Q_NAME = 0x85
    private const val Q_FILENAME = 0x86
    private const val Q_TYPE = 0x89
    private const val Q_START = 0x8A
    private const val Q_NAME2 = 0x97
    private const val Q_FILENAME2 = 0x98

    const val MULTIPART_RELATED = "application/vnd.wap.multipart.related"
    const val MULTIPART_MIXED = "application/vnd.wap.multipart.mixed"

    /** Well-known WSP content types (the ones that show up in MMS). */
    private val contentTypes = mapOf(
        0x00 to "*/*", 0x01 to "text/*", 0x02 to "text/html", 0x03 to "text/plain", 0x06 to "text/x-vCalendar",
        0x07 to "text/x-vCard", 0x0A to "application/*", 0x11 to "application/octet-stream", 0x1C to "image/*",
        0x1D to "image/gif", 0x1E to "image/jpeg", 0x1F to "image/tiff", 0x20 to "image/png",
        0x21 to "image/vnd.wap.wbmp", 0x22 to "application/vnd.wap.multipart.*", 0x23 to MULTIPART_MIXED,
        0x26 to "application/vnd.wap.multipart.alternative", 0x27 to "application/xml", 0x28 to "text/xml",
        0x33 to MULTIPART_RELATED, 0x3E to "application/vnd.wap.mms-message",
    )
    private val contentTypeCodes = contentTypes.entries.associate { (k, v) -> v to k }

    data class Part(
        val contentType: String,
        val data: ByteArray,
        val name: String? = null,
        val contentId: String? = null,
        val contentLocation: String? = null,
        val charset: Int? = null,
    ) {
        val isText get() = contentType.equals("text/plain", true)
        val isSmil get() = contentType.equals("application/smil", true)
        fun text(): String = String(data, charsetFor(charset ?: CHARSET_UTF8))
        val fileName: String? get() = name ?: contentLocation
    }

    data class Pdu(
        val type: Int,
        val transactionId: String? = null,
        val version: Int = VERSION_1_2,
        val from: String? = null,
        val to: List<String> = emptyList(),
        val cc: List<String> = emptyList(),
        val subject: String? = null,
        /** Seconds since 1970. */
        val date: Long = 0,
        val messageId: String? = null,
        val contentLocation: String? = null,
        val messageSize: Long = 0,
        /** Seconds; relative when [expiryRelative]. */
        val expiry: Long = 0,
        val expiryRelative: Boolean = true,
        val contentType: String? = null,
        val responseStatus: Int = 0,
        val status: Int = 0,
        val parts: List<Part> = emptyList(),
    ) {
        /** Every text part, joined. */
        val text: String get() = parts.filter { it.isText }.joinToString("\n") { it.text() }.trim()
        val media: List<Part> get() = parts.filter { !it.isText && !it.isSmil }
    }

    // ---------------------------------------------------------------- Encoding

    /** Phone numbers get "/TYPE=PLMN"; emails go as they are. */
    fun address(a: String): String {
        val n = PhoneNumbers.normalize(a)
        return if (PhoneNumbers.isEmail(n) || n.contains("/TYPE=")) n else "$n/TYPE=PLMN"
    }

    /** Builds an M-Send.req with a SMIL layout so every phone shows the parts in order. */
    fun encodeSendReq(
        to: List<String>,
        parts: List<Part>,
        transactionId: String,
        subject: String? = null,
        deliveryReport: Boolean = false,
        date: Long = 0,
    ): ByteArray {
        val o = Out()
        o.byte(MESSAGE_TYPE); o.short(SEND_REQ)
        o.byte(TRANSACTION_ID); o.text(transactionId)
        o.byte(MMS_VERSION); o.short(VERSION_1_2)
        if (date > 0) { o.byte(DATE); o.longInt(date) }
        // From: let the network fill it in (insert-address-token).
        o.byte(FROM); o.byte(1); o.byte(0x81)
        to.forEach { o.byte(TO); o.encodedString(address(it)) }
        if (!subject.isNullOrBlank()) { o.byte(SUBJECT); o.encodedString(subject) }
        o.byte(MESSAGE_CLASS); o.short(0x00) // personal
        o.byte(DELIVERY_REPORT); o.short(if (deliveryReport) 0x00 else 0x01) // 0x80 yes, 0x81 no
        o.byte(READ_REPORT); o.short(0x01)

        val all = withSmil(parts)
        // Content-Type must be the last header.
        o.byte(CONTENT_TYPE)
        val ct = Out()
        ct.short(contentTypeCodes.getValue(MULTIPART_RELATED))
        ct.byte(Q_START); ct.text("<smil>")
        ct.byte(Q_TYPE); ct.text("application/smil")
        o.valueLength(ct.size()); o.bytes(ct.toByteArray())
        o.multipart(all)
        return o.toByteArray()
    }

    /** Tells the network we got the message (sent after a successful download). */
    fun encodeNotifyResp(transactionId: String, status: Int = STATUS_RETRIEVED): ByteArray {
        val o = Out()
        o.byte(MESSAGE_TYPE); o.short(NOTIFYRESP_IND)
        o.byte(TRANSACTION_ID); o.text(transactionId)
        o.byte(MMS_VERSION); o.short(VERSION_1_2)
        o.byte(STATUS); o.byte(status)
        o.byte(REPORT_ALLOWED); o.short(0x01)
        return o.toByteArray()
    }

    /** Adds a SMIL part (and content ids) when there isn't one, so the layout is predictable. */
    fun withSmil(parts: List<Part>): List<Part> {
        if (parts.any { it.isSmil }) return parts
        val named = parts.mapIndexed { i, p ->
            val ext = extensionFor(p.contentType)
            val base = (p.name ?: p.contentLocation ?: (if (p.isText) "text_$i.txt" else "part_$i.$ext")).filter { it.code in 0x20..0x7E && it != '"' }
            p.copy(
                name = base, contentLocation = base, contentId = "<$base>",
                charset = if (p.isText) (p.charset ?: CHARSET_UTF8) else p.charset,
            )
        }
        val body = StringBuilder()
        body.append("<smil><head><layout><root-layout/>")
        body.append("<region id=\"Image\" fit=\"meet\" top=\"0\" left=\"0\" height=\"80%\" width=\"100%\"/>")
        body.append("<region id=\"Text\" top=\"80%\" left=\"0\" height=\"20%\" width=\"100%\"/>")
        body.append("</layout></head><body>")
        named.forEach { p ->
            val tag = when {
                p.isText -> "text"
                p.contentType.startsWith("image/") -> "img"
                p.contentType.startsWith("video/") -> "video"
                p.contentType.startsWith("audio/") -> "audio"
                else -> "ref"
            }
            val region = when (tag) { "text" -> " region=\"Text\""; "img", "video" -> " region=\"Image\""; else -> "" }
            body.append("<par dur=\"5000ms\"><$tag src=\"${p.contentLocation}\"$region/></par>")
        }
        body.append("</body></smil>")
        val smil = Part("application/smil", body.toString().toByteArray(), name = "smil.xml", contentId = "<smil>", contentLocation = "smil.xml")
        return listOf(smil) + named
    }

    fun extensionFor(type: String): String = when (type.lowercase()) {
        "image/jpeg", "image/jpg" -> "jpg"
        "image/png" -> "png"
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "image/heic" -> "heic"
        "video/mp4" -> "mp4"
        "video/3gpp" -> "3gp"
        "audio/amr" -> "amr"
        "audio/mpeg" -> "mp3"
        "audio/mp4", "audio/aac" -> "m4a"
        "text/x-vcard", "text/vcard" -> "vcf"
        "text/plain" -> "txt"
        "application/pdf" -> "pdf"
        else -> "bin"
    }

    private class Out : ByteArrayOutputStream() {
        fun byte(v: Int) = write(v and 0xFF)
        fun bytes(b: ByteArray) = write(b, 0, b.size)
        fun short(v: Int) = byte(v or 0x80)

        fun text(s: String) {
            val b = s.toByteArray(Charsets.UTF_8)
            if (b.isNotEmpty() && (b[0].toInt() and 0xFF) > 0x7F) byte(0x7F)
            bytes(b); byte(0)
        }

        fun quoted(s: String) { byte(0x22); bytes(s.toByteArray(Charsets.UTF_8)); byte(0) }

        /** Plain ASCII as a text string; anything else is tagged UTF-8. */
        fun encodedString(s: String) {
            if (s.all { it.code in 0x20..0x7E }) { text(s); return }
            val b = s.toByteArray(Charsets.UTF_8)
            val inner = Out()
            inner.short(CHARSET_UTF8)
            if (b.isNotEmpty() && (b[0].toInt() and 0xFF) > 0x7F) inner.byte(0x7F)
            inner.bytes(b); inner.byte(0)
            valueLength(inner.size()); bytes(inner.toByteArray())
        }

        fun uintvar(v0: Long) {
            var v = v0
            val tmp = ArrayList<Int>()
            tmp += (v and 0x7F).toInt()
            v = v ushr 7
            while (v > 0) { tmp += ((v and 0x7F) or 0x80).toInt(); v = v ushr 7 }
            for (i in tmp.indices.reversed()) byte(tmp[i])
        }

        fun valueLength(n: Int) { if (n < 31) byte(n) else { byte(31); uintvar(n.toLong()) } }

        fun longInt(v: Long) {
            var x = v
            val tmp = ArrayList<Int>()
            do { tmp += (x and 0xFF).toInt(); x = x ushr 8 } while (x > 0)
            byte(tmp.size)
            for (i in tmp.indices.reversed()) byte(tmp[i])
        }

        fun multipart(parts: List<Part>) {
            uintvar(parts.size.toLong())
            parts.forEach { p ->
                val h = Out()
                // Content-type: media type plus charset / name parameters.
                val ct = Out()
                val code = contentTypeCodes[p.contentType.lowercase()]
                if (code != null) ct.short(code) else ct.text(p.contentType)
                p.charset?.let { ct.byte(Q_CHARSET); ct.integer(it.toLong()) }
                p.name?.let { ct.byte(Q_NAME); ct.text(it) }
                h.valueLength(ct.size()); h.bytes(ct.toByteArray())
                p.contentLocation?.let { h.byte(P_CONTENT_LOCATION); h.text(it) }
                p.contentId?.let { id -> h.byte(P_CONTENT_ID); h.quoted(if (id.startsWith("<")) id else "<$id>") }
                uintvar(h.size().toLong())
                uintvar(p.data.size.toLong())
                bytes(h.toByteArray())
                bytes(p.data)
            }
        }

        fun integer(v: Long) { if (v in 0..127) short(v.toInt()) else longInt(v) }
    }

    // ---------------------------------------------------------------- Decoding

    class PduException(msg: String) : Exception(msg)

    fun parse(bytes: ByteArray): Pdu {
        val r = Reader(bytes)
        var type = -1
        var tid: String? = null
        var version = VERSION_1_2
        var from: String? = null
        val to = ArrayList<String>()
        val cc = ArrayList<String>()
        var subject: String? = null
        var date = 0L
        var mid: String? = null
        var loc: String? = null
        var size = 0L
        var expiry = 0L
        var expiryRel = true
        var ct: String? = null
        var resp = 0
        var status = 0
        var parts: List<Part> = emptyList()

        while (r.more()) {
            val field = r.u8()
            if (field < 0x80) {
                // Application header: "name\0value\0".
                r.pos--
                r.text(); r.skipValue()
                continue
            }
            when (field) {
                MESSAGE_TYPE -> type = r.u8()
                TRANSACTION_ID -> tid = r.text()
                MMS_VERSION -> version = r.u8() and 0x7F
                MESSAGE_ID -> mid = r.text()
                CONTENT_LOCATION -> loc = r.text()
                FROM -> {
                    val len = r.valueLength()
                    val end = r.pos + len
                    val token = r.peek()
                    if (token == 0x80) { r.pos++; from = r.encodedString() }
                    r.pos = end
                }
                TO -> to += r.encodedString()
                CC -> cc += r.encodedString()
                BCC -> r.encodedString()
                SUBJECT -> subject = r.encodedString()
                DATE -> date = r.longInt()
                MESSAGE_SIZE -> size = r.longInt()
                EXPIRY -> {
                    val len = r.valueLength()
                    val end = r.pos + len
                    val token = r.u8()
                    expiryRel = token == 0x81
                    expiry = r.longInt()
                    r.pos = end
                }
                RESPONSE_STATUS -> resp = r.u8()
                STATUS -> status = r.u8()
                CONTENT_TYPE -> {
                    val c = r.contentType()
                    ct = c.type
                    if (c.type.startsWith("application/vnd.wap.multipart")) parts = r.multipart(r.size)
                    else if (r.more()) parts = listOf(Part(c.type, r.take(r.size - r.pos), c.name, charset = c.charset))
                    r.pos = r.size
                }
                else -> r.skipValue()
            }
        }
        if (type < 0) throw PduException("Not an MMS message.")
        return Pdu(
            type = type, transactionId = tid, version = version, from = from?.let(::cleanAddress), to = to.map(::cleanAddress),
            cc = cc.map(::cleanAddress), subject = subject, date = date, messageId = mid, contentLocation = loc, messageSize = size,
            expiry = expiry, expiryRelative = expiryRel, contentType = ct, responseStatus = resp, status = status, parts = parts,
        )
    }

    /** "+15551234567/TYPE=PLMN" → "+15551234567". */
    fun cleanAddress(a: String): String = a.substringBefore("/TYPE=").trim()

    fun charsetFor(mib: Int): Charset = runCatching {
        when (mib) {
            CHARSET_UTF8, 0 -> Charsets.UTF_8
            3 -> Charsets.US_ASCII
            4 -> Charsets.ISO_8859_1
            1000 -> Charsets.UTF_16BE
            1015 -> Charsets.UTF_16
            1013 -> Charsets.UTF_16BE
            1014 -> Charsets.UTF_16LE
            2026 -> Charset.forName("Big5")
            17 -> Charset.forName("Shift_JIS")
            else -> Charsets.UTF_8
        }
    }.getOrDefault(Charsets.UTF_8)

    private class ContentType(val type: String, val charset: Int?, val name: String?)

    private class Reader(val b: ByteArray, var pos: Int = 0, var size: Int = b.size) {
        fun more() = pos < size
        fun peek(): Int = if (pos < size) b[pos].toInt() and 0xFF else throw PduException("Message is cut short.")
        fun u8(): Int = peek().also { pos++ }
        fun take(n: Int): ByteArray {
            if (n < 0 || pos + n > b.size) throw PduException("Message is cut short.")
            return b.copyOfRange(pos, pos + n).also { pos += n }
        }

        fun uintvar(): Long {
            var v = 0L
            var i = 0
            while (true) {
                val x = u8()
                v = (v shl 7) or (x and 0x7F).toLong()
                if (x and 0x80 == 0) return v
                if (++i > 5) throw PduException("Bad length.")
            }
        }

        fun valueLength(): Int {
            val x = u8()
            return when {
                x < 31 -> x
                x == 31 -> uintvar().toInt()
                else -> throw PduException("Bad length.")
            }
        }

        fun rawText(): ByteArray {
            if (peek() == 0x7F || peek() == 0x22) pos++
            val start = pos
            while (pos < size && b[pos].toInt() != 0) pos++
            val out = b.copyOfRange(start, pos)
            if (pos < size) pos++ // the terminating zero
            return out
        }

        fun text(): String = String(rawText(), Charsets.UTF_8)

        fun longInt(): Long {
            val n = u8()
            if (n > 8) throw PduException("Bad number.")
            var v = 0L
            repeat(n) { v = (v shl 8) or u8().toLong() }
            return v
        }

        /** Short or long integer. */
        fun integer(): Long {
            val x = peek()
            return if (x >= 0x80) (u8() and 0x7F).toLong() else longInt()
        }

        fun encodedString(): String {
            val x = peek()
            if (x > 31) return text()
            val len = valueLength()
            val end = pos + len
            val cs = integer().toInt()
            val raw = rawText()
            pos = end
            return String(raw, charsetFor(cs))
        }

        /** Skips any header value without understanding it. */
        fun skipValue() {
            val x = peek()
            when {
                x >= 0x80 -> pos++
                x <= 30 -> pos += 1 + x
                x == 31 -> { pos++; val n = uintvar().toInt(); pos += n }
                else -> rawText()
            }
        }

        fun contentType(): ContentType {
            val x = peek()
            if (x >= 0x80) return ContentType(contentTypes[u8() and 0x7F] ?: "application/octet-stream", null, null)
            if (x > 31) return ContentType(text(), null, null)
            val len = valueLength()
            val end = pos + len
            val mt = peek()
            val type = when {
                mt >= 0x80 -> contentTypes[u8() and 0x7F] ?: "application/octet-stream"
                mt > 31 -> text()
                else -> { longInt(); "application/octet-stream" }
            }
            var charset: Int? = null
            var name: String? = null
            while (pos < end) {
                val p = peek()
                if (p >= 0x80) {
                    pos++
                    when (p) {
                        Q_CHARSET -> charset = if (peek() > 31 && peek() < 0x80) { text(); null } else integer().toInt()
                        Q_NAME, Q_NAME2, Q_FILENAME, Q_FILENAME2 -> name = text()
                        Q_TYPE -> if (peek() >= 0x80) pos++ else if (peek() > 31) text() else integer()
                        Q_START -> text()
                        else -> skipValue()
                    }
                } else if (p > 31) {
                    // Untyped parameter: "name\0" followed by a text or integer value.
                    val key = text().lowercase()
                    val v = if (peek() in 32..127) text() else { integer().toString() }
                    if (key == "name" || key == "filename") name = v
                    if (key == "charset") v.toIntOrNull()?.let { charset = it }
                } else {
                    skipValue()
                }
            }
            pos = end
            return ContentType(type, charset, name)
        }

        fun multipart(limit: Int): List<Part> {
            if (pos >= limit) return emptyList()
            val count = uintvar().toInt()
            val out = ArrayList<Part>()
            repeat(count) {
                if (pos >= limit) return out
                val hLen = uintvar().toInt()
                val dLen = uintvar().toInt()
                val hStart = pos
                val hEnd = hStart + hLen
                val ct = contentType()
                var loc: String? = null
                var cid: String? = null
                var dispName: String? = null
                while (pos < hEnd) {
                    val h = peek()
                    if (h >= 0x80) {
                        pos++
                        when (h) {
                            P_CONTENT_LOCATION -> loc = text()
                            P_CONTENT_ID -> cid = text()
                            P_CONTENT_DISPOSITION, P_CONTENT_DISPOSITION2 -> {
                                val dl = valueLength()
                                val dEnd = pos + dl
                                if (peek() >= 0x80) pos++ else text()
                                while (pos < dEnd) {
                                    val q = peek()
                                    if (q == Q_FILENAME || q == Q_FILENAME2 || q == Q_NAME || q == Q_NAME2) { pos++; dispName = text() }
                                    else if (q >= 0x80) { pos++; skipValue() }
                                    else { text(); skipValue() }
                                }
                                pos = dEnd
                            }
                            else -> skipValue()
                        }
                    } else {
                        text(); if (pos < hEnd) skipValue()
                    }
                }
                pos = hEnd
                val data = take(dLen)
                if (ct.type.startsWith("application/vnd.wap.multipart")) {
                    // A multipart inside a part (e.g. multipart/alternative): flatten it.
                    out += Reader(data).multipart(data.size)
                } else {
                    out += Part(ct.type, data, ct.name ?: dispName, cid, loc, ct.charset)
                }
            }
            return out
        }
    }
}
