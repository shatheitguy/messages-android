package com.messages.shatheitguy.data

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import android.provider.BlockedNumberContract.BlockedNumbers

/** The phone's own blocked-numbers list (shared with the Phone app), which the default SMS app may read and edit. */
object Blocked {
    fun canBlock(ctx: Context) = runCatching { BlockedNumberContract.canCurrentUserBlockNumbers(ctx) }.getOrDefault(false)

    fun isBlocked(ctx: Context, number: String): Boolean =
        number.isNotBlank() && runCatching { BlockedNumberContract.isBlocked(ctx, number) }.getOrDefault(false)

    fun list(ctx: Context): List<Pair<Long, String>> = runCatching {
        val out = ArrayList<Pair<Long, String>>()
        ctx.contentResolver.query(
            BlockedNumbers.CONTENT_URI, arrayOf(BlockedNumbers.COLUMN_ID, BlockedNumbers.COLUMN_ORIGINAL_NUMBER), null, null, null,
        )?.use { c -> while (c.moveToNext()) out += c.getLong(0) to (c.getString(1) ?: "") }
        out
    }.getOrDefault(emptyList())

    fun block(ctx: Context, number: String): Boolean = runCatching {
        ctx.contentResolver.insert(BlockedNumbers.CONTENT_URI, ContentValues().apply { put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) }) != null
    }.getOrDefault(false)

    fun unblock(ctx: Context, number: String): Boolean =
        runCatching { BlockedNumberContract.unblock(ctx, number) > 0 }.getOrDefault(false)
}
