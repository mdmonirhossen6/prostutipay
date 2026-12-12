package com.prostuti.bd.payverify.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.prostuti.bd.payverify.model.PaymentProvider
import com.prostuti.bd.payverify.model.PaymentRecord
import java.util.Locale

class PaymentDbHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION),
    PaymentStore {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_PAYMENTS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TRX_ID TEXT NOT NULL UNIQUE,
                $COL_PROVIDER TEXT NOT NULL,
                $COL_AMOUNT_TK REAL NOT NULL,
                $COL_SENDER_NUMBER TEXT,
                $COL_SMS_TIME_MILLIS INTEGER,
                $COL_RECEIVED_AT_MILLIS INTEGER NOT NULL,
                $COL_RAW_BODY TEXT NOT NULL,
                $COL_SENDER_ADDRESS TEXT NOT NULL,
                $COL_SYNCED INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX idx_payments_time ON $TABLE_PAYMENTS ($COL_RECEIVED_AT_MILLIS DESC)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Schema v1 - future migrations go here without dropping user data.
    }

    override fun insertOrIgnore(record: PaymentRecord): Boolean {
        val normalizedTrxId = record.trxId.trim().uppercase(Locale.US)
        if (normalizedTrxId.isEmpty()) return false

        val values = ContentValues().apply {
            put(COL_TRX_ID, normalizedTrxId)
            put(COL_PROVIDER, record.provider.name)
            put(COL_AMOUNT_TK, record.amountTk)
            if (record.senderNumber != null) {
                put(COL_SENDER_NUMBER, record.senderNumber)
            } else {
                putNull(COL_SENDER_NUMBER)
            }
            if (record.smsTimeMillis != null) {
                put(COL_SMS_TIME_MILLIS, record.smsTimeMillis)
            } else {
                putNull(COL_SMS_TIME_MILLIS)
            }
            put(COL_RECEIVED_AT_MILLIS, record.receivedAtMillis)
            put(COL_RAW_BODY, record.rawBody)
            put(COL_SENDER_ADDRESS, record.senderAddress)
            put(COL_SYNCED, record.synced)
        }

        val rowId = writableDatabase.insertWithOnConflict(
            TABLE_PAYMENTS,
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
        return rowId != -1L
    }

    override fun getLatestPayments(limit: Int): List<PaymentRecord> {
        val safeLimit = limit.coerceIn(1, 500)
        val result = ArrayList<PaymentRecord>()
        readableDatabase.rawQuery(
            """
            SELECT $COL_ID, $COL_TRX_ID, $COL_PROVIDER, $COL_AMOUNT_TK, $COL_SENDER_NUMBER,
                   $COL_SMS_TIME_MILLIS, $COL_RECEIVED_AT_MILLIS, $COL_RAW_BODY,
                   $COL_SENDER_ADDRESS, $COL_SYNCED
            FROM $TABLE_PAYMENTS
            ORDER BY COALESCE($COL_SMS_TIME_MILLIS, $COL_RECEIVED_AT_MILLIS) DESC, $COL_ID DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(safeLimit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursorToRecord(cursor))
            }
        }
        return result
    }

    override fun getTodayCount(startOfTodayMillis: Long): Int {
        readableDatabase.rawQuery(
            """
            SELECT COUNT(*)
            FROM $TABLE_PAYMENTS
            WHERE COALESCE($COL_SMS_TIME_MILLIS, $COL_RECEIVED_AT_MILLIS) >= ?
            """.trimIndent(),
            arrayOf(startOfTodayMillis.toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getInt(0)
            }
        }
        return 0
    }

    override fun getUnsyncedPayments(limit: Int): List<PaymentRecord> {
        val safeLimit = limit.coerceIn(1, 500)
        val result = ArrayList<PaymentRecord>()
        readableDatabase.rawQuery(
            """
            SELECT $COL_ID, $COL_TRX_ID, $COL_PROVIDER, $COL_AMOUNT_TK, $COL_SENDER_NUMBER,
                   $COL_SMS_TIME_MILLIS, $COL_RECEIVED_AT_MILLIS, $COL_RAW_BODY,
                   $COL_SENDER_ADDRESS, $COL_SYNCED
            FROM $TABLE_PAYMENTS
            WHERE $COL_SYNCED = 0
            ORDER BY $COL_RECEIVED_AT_MILLIS ASC, $COL_ID ASC
            LIMIT ?
            """.trimIndent(),
            arrayOf(safeLimit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursorToRecord(cursor))
            }
        }
        return result
    }

    override fun getUnsyncedCount(): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_PAYMENTS WHERE $COL_SYNCED = 0",
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getInt(0)
            }
        }
        return 0
    }

    override fun markSynced(trxIds: List<String>) {
        val normalized = trxIds
            .map { it.trim().uppercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .distinct()
        if (normalized.isEmpty()) return

        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply { put(COL_SYNCED, 1) }
            for (trxId in normalized) {
                db.update(TABLE_PAYMENTS, values, "$COL_TRX_ID = ?", arrayOf(trxId))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun cursorToRecord(cursor: Cursor): PaymentRecord {
        val providerName = cursor.getString(2)
        val provider = try {
            PaymentProvider.valueOf(providerName)
        } catch (_: IllegalArgumentException) {
            PaymentProvider.UNKNOWN
        }
        return PaymentRecord(
            id = cursor.getLong(0),
            trxId = cursor.getString(1),
            provider = provider,
            amountTk = cursor.getDouble(3),
            senderNumber = if (cursor.isNull(4)) null else cursor.getString(4),
            smsTimeMillis = if (cursor.isNull(5)) null else cursor.getLong(5),
            receivedAtMillis = cursor.getLong(6),
            rawBody = cursor.getString(7),
            senderAddress = cursor.getString(8),
            synced = cursor.getInt(9)
        )
    }

    companion object {
        private const val DATABASE_NAME = "prostuti_pay_verifier.db"
        private const val DATABASE_VERSION = 1

        const val TABLE_PAYMENTS = "payments"
        const val COL_ID = "id"
        const val COL_TRX_ID = "trxId"
        const val COL_PROVIDER = "provider"
        const val COL_AMOUNT_TK = "amountTk"
        const val COL_SENDER_NUMBER = "senderNumber"
        const val COL_SMS_TIME_MILLIS = "smsTimeMillis"
        const val COL_RECEIVED_AT_MILLIS = "receivedAtMillis"
        const val COL_RAW_BODY = "rawBody"
        const val COL_SENDER_ADDRESS = "senderAddress"
        const val COL_SYNCED = "synced"
    }
}
