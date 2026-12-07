package com.messages.shatheitguy.data

import android.net.Uri

data class Conversation(
    val threadId: Long,
    val recipients: List<String>,
    val snippet: String,
    /** Milliseconds. */
    val date: Long,
    val unread: Boolean,
    val hasAttachment: Boolean,
    val error: Boolean,
    val count: Int,
) {
    val isGroup get() = recipients.size > 1
}

data class Attachment(val uri: Uri, val mime: String, val name: String? = null, val size: Long = 0) {
    val isImage get() = mime.startsWith("image/")
    val isVideo get() = mime.startsWith("video/")
    val isAudio get() = mime.startsWith("audio/")
    val isContact get() = mime.contains("vcard", true)
}

enum class Status { Received, Sending, Sent, Delivered, NotDelivered, Failed, Downloading, NotDownloaded }

data class Message(
    val id: Long,
    val mms: Boolean,
    val threadId: Long,
    /** Sender for incoming messages; recipient for outgoing SMS. */
    val address: String,
    val body: String,
    /** Milliseconds. */
    val date: Long,
    val outgoing: Boolean,
    val status: Status,
    val attachments: List<Attachment> = emptyList(),
    val subId: Int = -1,
    val subject: String? = null,
    val read: Boolean = true,
    /** MMS waiting to be downloaded: its size in bytes (0 if unknown). */
    val pendingSize: Long = 0,
) {
    val key: String get() = (if (mms) "m" else "s") + id
    val uri: Uri get() = Uri.parse(if (mms) "content://mms/$id" else "content://sms/$id")
}

/** A contact phone number picked from the address book. */
data class ContactPick(val name: String, val number: String, val label: String, val photo: Uri?)
