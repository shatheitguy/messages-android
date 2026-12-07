package com.messages.shatheitguy.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsPduTest {
    private val jpeg = ByteArray(5000) { (it * 31 % 251).toByte() }

    @Test fun sendReqRoundTrip() {
        val parts = listOf(
            MmsPdu.Part("text/plain", "Hello 👋 from the park".toByteArray()),
            MmsPdu.Part("image/jpeg", jpeg, name = "IMG_0001.jpg"),
        )
        val bytes = MmsPdu.encodeSendReq(listOf("+1 555 123 4567", "07700900123"), parts, "T123", subject = "Trip")
        val pdu = MmsPdu.parse(bytes)
        assertEquals(MmsPdu.SEND_REQ, pdu.type)
        assertEquals("T123", pdu.transactionId)
        assertEquals(listOf("+15551234567", "07700900123"), pdu.to)
        assertEquals("Trip", pdu.subject)
        assertEquals(MmsPdu.MULTIPART_RELATED, pdu.contentType)
        assertEquals(3, pdu.parts.size) // SMIL + text + image
        assertTrue(pdu.parts[0].isSmil)
        assertTrue(pdu.parts[0].text().contains("IMG_0001.jpg"))
        assertEquals("Hello 👋 from the park", pdu.text)
        val img = pdu.media.single()
        assertEquals("image/jpeg", img.contentType)
        assertEquals("IMG_0001.jpg", img.name)
        assertEquals("<IMG_0001.jpg>", img.contentId)
        assertArrayEquals(jpeg, img.data)
    }

    @Test fun headerBytesMatchTheSpec() {
        val bytes = MmsPdu.encodeSendReq(listOf("123"), listOf(MmsPdu.Part("text/plain", "a".toByteArray())), "X")
        // Message type, transaction id and version come first, in that order.
        assertEquals(0x8C, bytes[0].toInt() and 0xFF)
        assertEquals(0x80, bytes[1].toInt() and 0xFF)
        assertEquals(0x98, bytes[2].toInt() and 0xFF)
        assertEquals('X'.code, bytes[3].toInt())
        assertEquals(0, bytes[4].toInt())
        assertEquals(0x8D, bytes[5].toInt() and 0xFF)
        assertEquals(0x92, bytes[6].toInt() and 0xFF)
    }

    @Test fun parsesNotificationInd() {
        // A notification as a carrier would send it.
        val o = java.io.ByteArrayOutputStream()
        fun w(vararg b: Int) = b.forEach { o.write(it) }
        fun t(s: String) { o.write(s.toByteArray()); o.write(0) }
        w(0x8C, 0x82)                         // m-notification-ind
        w(0x98); t("tid-42")                  // transaction id
        w(0x8D, 0x92)                         // version 1.2
        w(0x89, 14, 0x80); t("+15550001111")  // from, address-present
        w(0x8A, 0x80)                         // class personal
        w(0x8E, 2, 0x30, 0x39)                // size 12345
        w(0x88, 5, 0x81, 3, 0x09, 0x3A, 0x80) // expiry: relative, 604800 s
        w(0x83); t("http://mmsc.example.com/abc")
        val pdu = MmsPdu.parse(o.toByteArray())
        assertEquals(MmsPdu.NOTIFICATION_IND, pdu.type)
        assertEquals("tid-42", pdu.transactionId)
        assertEquals("+15550001111", pdu.from)
        assertEquals(12345L, pdu.messageSize)
        assertEquals(604800L, pdu.expiry)
        assertTrue(pdu.expiryRelative)
        assertEquals("http://mmsc.example.com/abc", pdu.contentLocation)
    }

    @Test fun parsesRetrieveConfWithUtf8Subject() {
        // Same body layout as a send request; only the message type differs.
        val send = MmsPdu.encodeSendReq(listOf("+15551234567"), listOf(MmsPdu.Part("text/plain", "Ça va?".toByteArray())), "T", subject = "Größe")
        send[1] = 0x84.toByte()
        val pdu = MmsPdu.parse(send)
        assertEquals(MmsPdu.RETRIEVE_CONF, pdu.type)
        assertEquals("Größe", pdu.subject)
        assertEquals("Ça va?", pdu.text)
        assertNull(pdu.from)
    }

    @Test fun notifyResp() {
        val pdu = MmsPdu.parse(MmsPdu.encodeNotifyResp("abc"))
        assertEquals(MmsPdu.NOTIFYRESP_IND, pdu.type)
        assertEquals("abc", pdu.transactionId)
        assertEquals(MmsPdu.STATUS_RETRIEVED, pdu.status)
    }

    @Test fun longPartsUseUintvarLengths() {
        val big = ByteArray(300_000) { it.toByte() }
        val pdu = MmsPdu.parse(MmsPdu.encodeSendReq(listOf("1234567"), listOf(MmsPdu.Part("video/mp4", big)), "T"))
        assertArrayEquals(big, pdu.media.single().data)
    }
}
