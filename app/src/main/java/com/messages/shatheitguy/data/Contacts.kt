package com.messages.shatheitguy.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Looks up names and photos in the address book, with a small cache. */
object Contacts {
    data class Info(val name: String?, val photo: Uri?, val lookupUri: Uri?)

    private val cache = ConcurrentHashMap<String, Info>()
    private val photos = ConcurrentHashMap<String, Bitmap>()

    fun allowed(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun clear() { cache.clear(); photos.clear() }

    fun lookup(ctx: Context, number: String): Info {
        if (number.isBlank()) return Info(null, null, null)
        cache[number]?.let { return it }
        val info = if (!allowed(ctx)) Info(null, null, null) else runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            ctx.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI,
                    ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.LOOKUP_KEY),
                null, null, null,
            )?.use { c ->
                if (c.moveToFirst()) Info(
                    c.getString(0),
                    c.getString(1)?.let(Uri::parse),
                    ContactsContract.Contacts.getLookupUri(c.getLong(2), c.getString(3)),
                ) else null
            } ?: Info(null, null, null)
        }.getOrDefault(Info(null, null, null))
        cache[number] = info
        return info
    }

    fun isKnown(ctx: Context, number: String) = lookup(ctx, number).name != null

    /** A friendly name: the contact's name, or the number formatted for this country. */
    fun name(ctx: Context, number: String): String = lookup(ctx, number).name ?: format(number)

    fun names(ctx: Context, numbers: List<String>): String = when (numbers.size) {
        0 -> "New Message"
        1 -> name(ctx, numbers[0])
        else -> {
            val n = numbers.map { firstName(name(ctx, it)) }
            if (n.size <= 3) n.dropLast(1).joinToString(", ") + " & " + n.last()
            else n.take(2).joinToString(", ") + " & ${n.size - 2} more"
        }
    }

    private fun firstName(full: String) = if (full.any { it.isDigit() }) full else full.substringBefore(' ')

    fun format(number: String): String {
        if (!PhoneNumbers.canReply(number) || PhoneNumbers.isEmail(number)) return number
        if (number.filter { it.isDigit() }.length < 7) return number
        return runCatching { PhoneNumberUtils.formatNumber(number, Locale.getDefault().country) }.getOrNull() ?: number
    }

    fun photo(ctx: Context, uri: Uri?): Bitmap? {
        uri ?: return null
        photos[uri.toString()]?.let { return it }
        val b = runCatching { ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull() ?: return null
        photos[uri.toString()] = b
        return b
    }

    /** Contacts whose name or number matches [query], for the To: field. */
    fun search(ctx: Context, query: String, limit: Int = 60): List<ContactPick> {
        if (!allowed(ctx)) return emptyList()
        val base = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val uri = if (query.isBlank()) base
        else Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(query))
        val out = ArrayList<ContactPick>()
        val seen = HashSet<String>()
        runCatching {
            ctx.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.TYPE,
                    ContactsContract.CommonDataKinds.Phone.LABEL,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                ),
                null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC",
            )?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val name = c.getString(0) ?: continue
                    val number = c.getString(1) ?: continue
                    if (!seen.add(name + "|" + PhoneNumbers.key(listOf(number)))) continue
                    val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(ctx.resources, c.getInt(2), c.getString(3)).toString()
                    out += ContactPick(name, number, label, c.getString(4)?.let(Uri::parse))
                }
            }
        }
        return out
    }
}
