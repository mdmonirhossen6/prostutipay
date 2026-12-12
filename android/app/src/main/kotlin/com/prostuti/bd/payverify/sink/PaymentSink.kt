package com.prostuti.bd.payverify.sink

import com.prostuti.bd.payverify.model.PaymentRecord

/**
 * Destination abstraction for verified incoming payment records.
 *
 * Currently only [LocalSink] is active. When Firebase is wired in later,
 * [FirestoreSink] can implement this interface (and/or be driven by
 * `PaymentSyncWorker` reading `synced == 0` rows) without changing SMS
 * reception, filtering, or parsing.
 */
interface PaymentSink {
    fun onPayment(record: PaymentRecord): Boolean
}
