package com.prostuti.bd.payverify.sink

import android.content.Context
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.prostuti.bd.payverify.model.PaymentRecord
import com.prostuti.bd.payverify.sync.DeviceIdProvider
import com.prostuti.bd.payverify.sync.FirebaseInitResult
import com.prostuti.bd.payverify.sync.FirebaseSetup
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.util.Date
import java.util.Locale

object FirestorePaymentMapper {
    fun normalizeTrxId(trxId: String): String = trxId.trim().uppercase(Locale.US)

    fun toFirestoreMap(
        record: PaymentRecord,
        deviceId: String,
        uploadedAtValue: Any = FieldValue.serverTimestamp()
    ): Map<String, Any?> {
        val normalizedTrxId = normalizeTrxId(record.trxId)
        val smsTimestamp: Timestamp? = record.smsTimeMillis?.let { millis ->
            Timestamp(Date(millis))
        }
        return hashMapOf(
            "trxId" to normalizedTrxId,
            "provider" to record.provider.name,
            "amount" to record.amountTk,
            "senderNumber" to record.senderNumber,
            "smsTime" to smsTimestamp,
            "rawText" to record.rawBody,
            "deviceId" to deviceId,
            "uploadedAt" to uploadedAtValue,
            "status" to "unmatched",
            "matchedRequestId" to null
        )
    }
}

sealed class FirestoreUploadResult {
    data class Success(val alreadyExisted: Boolean) : FirestoreUploadResult()
    data class Failure(val errorCode: String, val message: String) : FirestoreUploadResult()

    val isSuccess: Boolean get() = this is Success
}

class FirestoreSink(private val context: Context) : PaymentSink {
    private val appContext = context.applicationContext

    override fun onPayment(record: PaymentRecord): Boolean {
        return runBlocking {
            uploadPayment(record).isSuccess
        }
    }

    suspend fun uploadPayment(record: PaymentRecord): FirestoreUploadResult {
        val normalizedTrxId = FirestorePaymentMapper.normalizeTrxId(record.trxId)
        if (normalizedTrxId.isEmpty() || record.amountTk <= 0.0) {
            return FirestoreUploadResult.Failure(
                errorCode = "INVALID_RECORD",
                message = "অবৈধ পেমেন্ট রেকর্ড।"
            )
        }

        when (val init = FirebaseSetup.ensureInitialized(appContext)) {
            is FirebaseInitResult.Blocked -> {
                return FirestoreUploadResult.Failure(
                    errorCode = "RELEASE_BLOCKED",
                    message = init.reason
                )
            }
            is FirebaseInitResult.Ready -> Unit
        }

        val user = FirebaseAuth.getInstance().currentUser
            ?: return FirestoreUploadResult.Failure(
                errorCode = "UNAUTHENTICATED",
                message = "সিঙ্ক করতে আগে লগইন করুন।"
            )

        // Keep reference to user uid in case needed for logging; rules use auth + verifier claim.
        user.uid

        val firestore = FirebaseFirestore.getInstance()
        val docRef = firestore.collection(COLLECTION_SMS_PAYMENTS).document(normalizedTrxId)
        val deviceId = DeviceIdProvider.getDeviceId(appContext)
        val payload = FirestorePaymentMapper.toFirestoreMap(record, deviceId)

        return try {
            // Create-only: check if doc exists first; if rules only allow `create` (not `get`),
            // catch PERMISSION_DENIED on `get` and fall through to `set`.
            val exists = try {
                docRef.get().await().exists()
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    false
                } else {
                    throw e
                }
            }

            if (exists) {
                FirestoreUploadResult.Success(alreadyExisted = true)
            } else {
                docRef.set(payload).await()
                FirestoreUploadResult.Success(alreadyExisted = false)
            }
        } catch (e: FirebaseFirestoreException) {
            mapFirestoreException(e)
        } catch (_: IOException) {
            FirestoreUploadResult.Failure(
                errorCode = "OFFLINE",
                message = "ইন্টারনেট বা এমুলেটর সংযোগ নেই।"
            )
        } catch (t: Throwable) {
            FirestoreUploadResult.Failure(
                errorCode = "ERROR",
                message = t.localizedMessage ?: "সিঙ্ক ব্যর্থ হয়েছে।"
            )
        }
    }

    private fun mapFirestoreException(e: FirebaseFirestoreException): FirestoreUploadResult.Failure {
        return when (e.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> FirestoreUploadResult.Failure(
                errorCode = "PERMISSION_DENIED",
                message = "ফায়ারস্টোর অনুমতি নেই (verifier claim বা security rules পরীক্ষা করুন)।"
            )
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> FirestoreUploadResult.Failure(
                errorCode = "OFFLINE",
                message = "নেটওয়ার্ক বা এমুলেটর সংযোগ পাওয়া যাচ্ছে না (offline)।"
            )
            FirebaseFirestoreException.Code.UNAUTHENTICATED -> FirestoreUploadResult.Failure(
                errorCode = "UNAUTHENTICATED",
                message = "লগইন সেশন শেষ হয়েছে, আবার লগইন করুন।"
            )
            else -> FirestoreUploadResult.Failure(
                errorCode = e.code.name,
                message = e.localizedMessage ?: "সিঙ্ক ব্যর্থ হয়েছে (${e.code.name})।"
            )
        }
    }

    companion object {
        const val COLLECTION_SMS_PAYMENTS = "sms_payments"
    }
}
