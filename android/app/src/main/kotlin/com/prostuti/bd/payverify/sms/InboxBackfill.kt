package com.prostuti.bd.payverify.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.ContextCompat

data class BackfillResult(
    val scanned: Int,
    val inserted: Int,
    val permissionMissing: Boolean
) {
    fun toChannelMap(): Map<String, Any> = mapOf(
        "scanned" to scanned,
        "inserted" to inserted,
        "permissionMissing" to permissionMissing
    )
}

class InboxBackfill(private val context: Context) {
    private val appContext = context.applicationContext

    fun runLast48Hours(): BackfillResult {
        val hasReadSms = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasReadSms) {
            return BackfillResult(scanned = 0, inserted = 0, permissionMissing = true)
        }

        val cutoffMillis = System.currentTimeMillis() - FORTY_EIGHT_HOURS_MILLIS
        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        val selection = "${Telephony.Sms.DATE} >= ?"
        val selectionArgs = arrayOf(cutoffMillis.toString())
        val sortOrder = "${Telephony.Sms.DATE} ASC"

        var scanned = 0
        var inserted = 0
        val processor = SmsProcessor(appContext)

        val cursor = appContext.contentResolver.query(
            Uri.parse("content://sms/inbox"),
            projection,
            selection,
            selectionArgs,
            sortOrder
        )

        cursor?.use {
            val idxAddress = it.getColumnIndex(Telephony.Sms.ADDRESS)
            val idxBody = it.getColumnIndex(Telephony.Sms.BODY)
            val idxDate = it.getColumnIndex(Telephony.Sms.DATE)
            while (it.moveToNext()) {
                val address = if (idxAddress >= 0) it.getString(idxAddress) ?: "" else ""
                val body = if (idxBody >= 0) it.getString(idxBody) ?: "" else ""
                val dateMillis = if (idxDate >= 0) it.getLong(idxDate) else System.currentTimeMillis()
                if (body.isNotBlank()) {
                    scanned++
                    if (processor.process(address, body, dateMillis)) {
                        inserted++
                    }
                }
            }
        }

        return BackfillResult(scanned = scanned, inserted = inserted, permissionMissing = false)
    }

    companion object {
        private const val FORTY_EIGHT_HOURS_MILLIS = 48L * 60L * 60L * 1000L
    }
}
