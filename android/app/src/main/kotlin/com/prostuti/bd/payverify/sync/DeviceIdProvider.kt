package com.prostuti.bd.payverify.sync

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import java.util.UUID

object DeviceIdProvider {
    private const val PREFS_NAME = "prostuti_device_prefs"
    private const val KEY_FALLBACK_ID = "fallback_device_id"
    private const val KNOWN_BAD_ANDROID_ID = "9774d56d682e549c"

    @SuppressLint("HardwareIds")
    fun getDeviceId(context: Context): String {
        val appContext = context.applicationContext
        val androidId = try {
            Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
        } catch (_: Throwable) {
            null
        }
        if (!androidId.isNullOrBlank() && androidId != KNOWN_BAD_ANDROID_ID) {
            return androidId
        }
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_FALLBACK_ID, null)
        if (!existing.isNullOrBlank()) {
            return existing
        }
        val generated = "dev-${UUID.randomUUID()}"
        prefs.edit().putString(KEY_FALLBACK_ID, generated).apply()
        return generated
    }
}
