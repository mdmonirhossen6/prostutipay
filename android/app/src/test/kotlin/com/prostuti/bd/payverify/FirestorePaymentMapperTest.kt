package com.prostuti.bd.payverify

import com.google.firebase.Timestamp
import com.prostuti.bd.payverify.model.PaymentProvider
import com.prostuti.bd.payverify.model.PaymentRecord
import com.prostuti.bd.payverify.sink.FirestorePaymentMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestorePaymentMapperTest {

    @Test
    fun mapsFullPaymentRecordToFirestoreContract() {
        val smsMillis = 1_796_455_140_000L
        val record = PaymentRecord(
            id = 7L,
            trxId = "  dl57f0g03d ",
            provider = PaymentProvider.BKASH,
            amountTk = 139.50,
            senderNumber = "01608920854",
            smsTimeMillis = smsMillis,
            receivedAtMillis = smsMillis + 1000L,
            rawBody = "You have received Tk 139.50 from 01608920854. TrxID DL57F0G03D",
            senderAddress = "bKash",
            synced = 0
        )

        val sentinelServerTs = "SERVER_TS"
        val map = FirestorePaymentMapper.toFirestoreMap(
            record = record,
            deviceId = "device-abc-123",
            uploadedAtValue = sentinelServerTs
        )

        assertEquals("DL57F0G03D", map["trxId"])
        assertEquals("BKASH", map["provider"])
        assertEquals(139.50, map["amount"] as Double, 0.0001)
        assertEquals("01608920854", map["senderNumber"])
        assertTrue(map["smsTime"] is Timestamp)
        assertEquals(smsMillis / 1000L, (map["smsTime"] as Timestamp).seconds)
        assertEquals(record.rawBody, map["rawText"])
        assertEquals("device-abc-123", map["deviceId"])
        assertEquals(sentinelServerTs, map["uploadedAt"])
        assertEquals("unmatched", map["status"])
        assertTrue(map.containsKey("matchedRequestId"))
        assertNull(map["matchedRequestId"])
    }

    @Test
    fun mapsNullSenderNumberAndNullSmsTimeForNpsbOrGenericPayments() {
        val record = PaymentRecord(
            id = 8L,
            trxId = "76anlt5m",
            provider = PaymentProvider.NAGAD,
            amountTk = 500.0,
            senderNumber = null,
            smsTimeMillis = null,
            receivedAtMillis = 1_796_455_200_000L,
            rawBody = "NPSB Money Received Tk 500.00 TxnID 76ANLT5M",
            senderAddress = "NAGAD",
            synced = 0
        )

        val map = FirestorePaymentMapper.toFirestoreMap(
            record = record,
            deviceId = "device-xyz",
            uploadedAtValue = "TS"
        )

        assertEquals("76ANLT5M", map["trxId"])
        assertEquals("NAGAD", map["provider"])
        assertEquals(500.0, map["amount"] as Double, 0.0001)
        assertTrue(map.containsKey("senderNumber"))
        assertNull(map["senderNumber"])
        assertTrue(map.containsKey("smsTime"))
        assertNull(map["smsTime"])
        assertEquals("unmatched", map["status"])
        assertNull(map["matchedRequestId"])
    }
}
