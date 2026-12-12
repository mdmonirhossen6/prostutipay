package com.prostuti.bd.payverify

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.prostuti.bd.payverify.data.PaymentDbHelper
import com.prostuti.bd.payverify.model.PaymentProvider
import com.prostuti.bd.payverify.model.PaymentRecord
import com.prostuti.bd.payverify.sync.FirebaseSetup
import com.prostuti.bd.payverify.sync.PaymentSyncWorker
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emulator-based Android instrumentation test.
 * Requires Firebase Emulator Suite running (Auth: 9099, Firestore: 8080)
 * with seeded verifier@prostuti.test / verifier123 and `adb reverse` (or 10.0.2.2).
 */
@RunWith(AndroidJUnit4::class)
class FirestoreEmulatorSyncTest {

    @Test
    fun insertsFakePaymentLocallyRunsUploaderAndVerifiesEmulatorDoc() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        FirebaseSetup.ensureInitialized(context)

        FirebaseAuth.getInstance()
            .signInWithEmailAndPassword("verifier@prostuti.test", "verifier123")
            .await()

        val trxId = "EMUTEST${System.currentTimeMillis() % 1000000}"
        val db = PaymentDbHelper(context)
        val record = PaymentRecord(
            trxId = trxId,
            provider = PaymentProvider.BKASH,
            amountTk = 250.0,
            senderNumber = "01711111111",
            smsTimeMillis = System.currentTimeMillis(),
            receivedAtMillis = System.currentTimeMillis(),
            rawBody = "Instrumentation test payment TrxID $trxId",
            senderAddress = "bKash",
            synced = 0
        )
        assertTrue(db.insertOrIgnore(record))

        val summary = PaymentSyncWorker.runSync(context)
        assertEquals(null, summary.errorCode)
        assertTrue(summary.uploadedCount >= 1)

        val snap = FirebaseFirestore.getInstance()
            .collection("sms_payments")
            .document(trxId)
            .get()
            .await()

        assertTrue(snap.exists())
        assertEquals(trxId, snap.getString("trxId"))
        assertEquals("BKASH", snap.getString("provider"))
        assertEquals(250.0, snap.getDouble("amount") ?: 0.0, 0.001)
        assertEquals("unmatched", snap.getString("status"))
        assertNotNull(snap.getTimestamp("uploadedAt"))
    }
}
