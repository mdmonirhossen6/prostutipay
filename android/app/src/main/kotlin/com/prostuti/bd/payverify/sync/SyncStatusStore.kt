package com.prostuti.bd.payverify.sync

import android.content.Context
import java.util.Locale

class SyncStatusStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun recordSyncSuccess(timestampMillis: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong(KEY_LAST_SUCCESS_MILLIS, timestampMillis)
            .remove(KEY_LAST_ERROR_CODE)
            .remove(KEY_LAST_ERROR_MESSAGE)
            .apply()
    }

    fun recordSyncError(code: String, message: String) {
        prefs.edit()
            .putString(KEY_LAST_ERROR_CODE, code)
            .putString(KEY_LAST_ERROR_MESSAGE, message)
            .apply()
    }

    fun markItemFailed(trxId: String) {
        val key = trxId.trim().uppercase(Locale.US)
        if (key.isEmpty()) return
        val current = getFailedTrxIds().toMutableSet()
        if (current.add(key)) {
            prefs.edit().putStringSet(KEY_FAILED_TRX_IDS, current).apply()
        }
    }

    fun clearItemFailed(trxId: String) {
        val key = trxId.trim().uppercase(Locale.US)
        if (key.isEmpty()) return
        val current = getFailedTrxIds().toMutableSet()
        if (current.remove(key)) {
            prefs.edit().putStringSet(KEY_FAILED_TRX_IDS, current).apply()
        }
    }

    fun getFailedTrxIds(): Set<String> {
        return prefs.getStringSet(KEY_FAILED_TRX_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun getLastSuccessMillis(): Long = prefs.getLong(KEY_LAST_SUCCESS_MILLIS, 0L)

    fun getLastErrorCode(): String? = prefs.getString(KEY_LAST_ERROR_CODE, null)

    fun getLastErrorMessage(): String? = prefs.getString(KEY_LAST_ERROR_MESSAGE, null)

    fun toStatusMap(): Map<String, Any?> = mapOf(
        "lastSuccessMillis" to getLastSuccessMillis().takeIf { it > 0L },
        "lastErrorCode" to getLastErrorCode(),
        "lastErrorMessage" to getLastErrorMessage(),
        "failedTrxIds" to getFailedTrxIds().toList()
    )

    companion object {
        private const val PREFS_NAME = "prostuti_sync_status"
        private const val KEY_LAST_SUCCESS_MILLIS = "last_success_millis"
        private const val KEY_LAST_ERROR_CODE = "last_error_code"
        private const val KEY_LAST_ERROR_MESSAGE = "last_error_message"
        private const val KEY_FAILED_TRX_IDS = "failed_trx_ids"
    }
}
