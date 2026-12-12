package com.prostuti.bd.payverify

import com.prostuti.bd.payverify.data.PaymentStore
import com.prostuti.bd.payverify.model.PaymentProvider
import com.prostuti.bd.payverify.model.PaymentRecord
import com.prostuti.bd.payverify.sink.LocalSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class DuplicateTrxIdTest {

    private class InMemoryPaymentStore : PaymentStore {
        private val records = LinkedHashMap<String, PaymentRecord>()

        override fun insertOrIgnore(record: PaymentRecord): Boolean {
            val key = record.trxId.trim().uppercase(Locale.US)
            if (key.isEmpty() || records.containsKey(key)) return false
            records[key] = record.copy(id = (records.size + 1).toLong(), trxId = key)
            return true
        }

        override fun getLatestPayments(limit: Int): List<PaymentRecord> =
            records.values.reversed().take(limit)

        override fun getTodayCount(startOfTodayMillis: Long): Int =
            records.values.count { (it.smsTimeMillis ?: it.receivedAtMillis) >= startOfTodayMillis }

        override fun getUnsyncedPayments(limit: Int): List<PaymentRecord> =
            records.values.filter { it.synced == 0 }.take(limit)

        override fun getUnsyncedCount(): Int =
            records.values.count { it.synced == 0 }

        override fun markSynced(trxIds: List<String>) {
            for (trxId in trxIds) {
                val key = trxId.trim().uppercase(Locale.US)
                records[key]?.let { records[key] = it.copy(synced = 1) }
            }
        }
    }

    @Test
    fun localSinkIgnoresDuplicateTrxIdsIncludingLowercaseVariants() {
        val store = InMemoryPaymentStore()
        var callbackCount = 0
        val sink = LocalSink(store) { callbackCount++ }

        val first = PaymentRecord(
            trxId = "dl57f0g03d",
            provider = PaymentProvider.BKASH,
            amountTk = 139.00,
            senderNumber = "01608920854",
            smsTimeMillis = 1_700_000_000_000L,
            receivedAtMillis = 1_700_000_001_000L,
            rawBody = "You have received Tk 139.00...",
            senderAddress = "bKash"
        )
        val duplicate = first.copy(trxId = "  DL57F0G03D ")

        assertTrue(sink.onPayment(first))
        assertFalse(sink.onPayment(duplicate))
        assertEquals(1, callbackCount)
        assertEquals(1, store.getLatestPayments().size)
        assertEquals("DL57F0G03D", store.getLatestPayments().first().trxId)
    }
}
