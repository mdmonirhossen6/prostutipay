package com.prostuti.bd.payverify.data

import com.prostuti.bd.payverify.model.PaymentRecord

interface PaymentStore {
    fun insertOrIgnore(record: PaymentRecord): Boolean
    fun getLatestPayments(limit: Int = 50): List<PaymentRecord>
    fun getTodayCount(startOfTodayMillis: Long): Int
    fun getUnsyncedPayments(limit: Int = 100): List<PaymentRecord>
    fun getUnsyncedCount(): Int
    fun markSynced(trxIds: List<String>)
}
