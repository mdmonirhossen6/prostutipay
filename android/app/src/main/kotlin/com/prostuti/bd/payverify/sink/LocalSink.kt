package com.prostuti.bd.payverify.sink

import com.prostuti.bd.payverify.data.PaymentStore
import com.prostuti.bd.payverify.model.PaymentRecord
import java.util.Locale

class LocalSink(
    private val store: PaymentStore,
    private val onInserted: ((PaymentRecord) -> Unit)? = null
) : PaymentSink {

    override fun onPayment(record: PaymentRecord): Boolean {
        val normalized = record.copy(trxId = record.trxId.trim().uppercase(Locale.US))
        if (normalized.trxId.isEmpty()) return false
        val inserted = store.insertOrIgnore(normalized)
        if (inserted) {
            onInserted?.invoke(normalized)
        }
        return inserted
    }
}
