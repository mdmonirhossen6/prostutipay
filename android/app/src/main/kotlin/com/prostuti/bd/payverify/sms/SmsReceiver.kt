package com.prostuti.bd.payverify.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        val grouped = LinkedHashMap<String, Pair<StringBuilder, Long>>()
        for (sms in messages) {
            if (sms == null) continue
            val sender = (sms.originatingAddress ?: sms.displayOriginatingAddress ?: "").trim()
            val partBody = sms.messageBody ?: sms.displayMessageBody ?: ""
            val timestamp = sms.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            val existing = grouped[sender]
            if (existing == null) {
                grouped[sender] = StringBuilder(partBody) to timestamp
            } else {
                existing.first.append(partBody)
            }
        }

        val processor = SmsProcessor(context.applicationContext)
        for ((sender, pair) in grouped) {
            val fullBody = pair.first.toString()
            if (fullBody.isNotBlank()) {
                processor.process(sender, fullBody, pair.second)
            }
        }
    }
}
