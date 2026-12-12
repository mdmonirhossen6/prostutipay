package com.prostuti.bd.payverify.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.prostuti.bd.payverify.sync.HeartbeatWorker
import com.prostuti.bd.payverify.sync.PaymentSyncWorker

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON") {
            PaymentSyncWorker.schedulePeriodic(context)
            HeartbeatWorker.schedulePeriodic(context)
            try {
                VerifierForegroundService.start(context)
            } catch (_: Throwable) {
                // On Android 14+/15+ some OEMs restrict FGS launch from BOOT_COMPLETED if
                // battery exemption or special restrictions apply; ignore rather than crash.
            }
        }
    }
}
