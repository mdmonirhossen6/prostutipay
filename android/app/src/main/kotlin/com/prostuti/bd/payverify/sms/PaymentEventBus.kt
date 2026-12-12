package com.prostuti.bd.payverify.sms

import android.os.Handler
import android.os.Looper
import com.prostuti.bd.payverify.model.PaymentRecord
import java.util.concurrent.CopyOnWriteArraySet

object PaymentEventBus {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<(PaymentRecord) -> Unit>()

    fun addListener(listener: (PaymentRecord) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (PaymentRecord) -> Unit) {
        listeners.remove(listener)
    }

    fun emit(record: PaymentRecord) {
        if (listeners.isEmpty()) return
        mainHandler.post {
            for (listener in listeners) {
                listener(record)
            }
        }
    }
}
