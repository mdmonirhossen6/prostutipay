package com.prostuti.bd.payverify.sms

import android.content.Context
import com.prostuti.bd.payverify.data.PaymentDbHelper
import com.prostuti.bd.payverify.filter.SenderFilter
import com.prostuti.bd.payverify.filter.SenderFilterStore
import com.prostuti.bd.payverify.model.PaymentRecord
import com.prostuti.bd.payverify.parser.SmsParser
import com.prostuti.bd.payverify.sink.LocalSink
import com.prostuti.bd.payverify.sink.PaymentSink
import com.prostuti.bd.payverify.sync.PaymentSyncWorker

class SmsProcessor(context: Context) {
    private val appContext = context.applicationContext
    private val filterStore = SenderFilterStore(appContext)
    private val dbHelper = PaymentDbHelper(appContext)
    private val localSink: PaymentSink = LocalSink(dbHelper) { insertedRecord ->
        PaymentEventBus.emit(insertedRecord)
        PaymentSyncWorker.enqueueOneTime(appContext)
    }

    fun process(senderAddress: String, body: String, receivedAtMillis: Long): Boolean {
        val allowedSenders = filterStore.getSenders()
        if (!SenderFilter.matches(senderAddress, allowedSenders)) {
            return false
        }
        val parsed = SmsParser.parse(senderAddress, body, receivedAtMillis) ?: return false
        val record = PaymentRecord(
            trxId = parsed.trxId,
            provider = parsed.provider,
            amountTk = parsed.amountTk,
            senderNumber = parsed.senderNumber,
            smsTimeMillis = parsed.smsTimeMillis,
            receivedAtMillis = receivedAtMillis,
            rawBody = body,
            senderAddress = senderAddress.trim(),
            synced = 0
        )
        return localSink.onPayment(record)
    }
}
