package com.messages.shatheitguy.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.CarrierConfigManager
import android.telephony.SmsManager
import android.telephony.SubscriptionManager

/** The phone's active SIMs, for dual-SIM phones. */
object Sims {
    data class Sim(val subId: Int, val slot: Int, val name: String, val number: String?, val color: Int)

    private fun allowed(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun active(ctx: Context): List<Sim> {
        if (!allowed(ctx)) return emptyList()
        val sm = ctx.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return runCatching {
            sm.activeSubscriptionInfoList.orEmpty().map {
                val number = runCatching {
                    if (Build.VERSION.SDK_INT >= 33) sm.getPhoneNumber(it.subscriptionId) else @Suppress("DEPRECATION") it.number
                }.getOrNull()?.takeIf { n -> n.isNotBlank() }
                Sim(it.subscriptionId, it.simSlotIndex, (it.displayName ?: it.carrierName ?: "SIM ${it.simSlotIndex + 1}").toString(), number, it.iconTint)
            }.sortedBy { it.slot }
        }.getOrDefault(emptyList())
    }

    fun defaultSub(): Int = SubscriptionManager.getDefaultSmsSubscriptionId()

    /** The SIM to send from: the one the person picked, the phone's default for texts, or the first. */
    fun sendSub(ctx: Context, preferred: Int = Prefs.get(ctx).preferredSub): Int {
        val sims = active(ctx)
        if (preferred >= 0 && sims.any { it.subId == preferred }) return preferred
        val d = defaultSub()
        if (d >= 0) return d
        return sims.firstOrNull()?.subId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    fun ownNumbers(ctx: Context): List<String> = active(ctx).mapNotNull { it.number }

    fun smsManager(ctx: Context, subId: Int): SmsManager {
        val base = ctx.getSystemService(SmsManager::class.java) ?: @Suppress("DEPRECATION") SmsManager.getDefault()
        return if (subId >= 0) base.createForSubscriptionId(subId) else base
    }

    /** Largest MMS the carrier accepts, in bytes. */
    fun mmsMaxSize(ctx: Context, subId: Int): Int {
        val ccm = ctx.getSystemService(CarrierConfigManager::class.java)
        val v = runCatching { (if (subId >= 0) ccm?.getConfigForSubId(subId) else ccm?.config)?.getInt(CarrierConfigManager.KEY_MMS_MAX_MESSAGE_SIZE_INT, 0) }.getOrNull() ?: 0
        return if (v > 0) v else 300 * 1024
    }
}
