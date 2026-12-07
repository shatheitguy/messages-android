package com.messages.shatheitguy

import android.app.Application
import com.messages.shatheitguy.sms.Notifier

class MessagesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
    }
}
