package com.prostuti.bd.payverify.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.prostuti.bd.payverify.data.PaymentDbHelper
import com.prostuti.bd.payverify.data.PaymentStore
import com.prostuti.bd.payverify.sink.FirestoreSink
import com.prostuti.bd.payverify.sink.FirestoreUploadResult
import java.util.concurrent.TimeUnit

data class SyncRunSummary(
    val uploadedCount: Int,
    val failedCount: Int,
    val errorCode: String?,
    val errorMessage: String?
) {
    fun toChannelMap(): Map<String, Any?> = mapOf(
        "uploadedCount" to uploadedCount,
        "failedCount" to failedCount,
        "errorCode" to errorCode,
        "errorMessage" to errorMessage
    )
}

class PaymentSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val summary = runSync(applicationContext)
        return when (summary.errorCode) {
            null -> Result.success()
            "OFFLINE" -> Result.retry()
            else -> Result.failure()
        }
    }

    companion object {
        private const val ONE_TIME_WORK_NAME = "prostuti_payment_sync_one_time"
        private const val PERIODIC_WORK_NAME = "prostuti_payment_sync_periodic"

        suspend fun runSync(
            context: Context,
            store: PaymentStore = PaymentDbHelper(context.applicationContext),
            sink: FirestoreSink = FirestoreSink(context.applicationContext),
            statusStore: SyncStatusStore = SyncStatusStore(context.applicationContext)
        ): SyncRunSummary {
            val appContext = context.applicationContext
            when (val init = FirebaseSetup.ensureInitialized(appContext)) {
                is FirebaseInitResult.Blocked -> {
                    statusStore.recordSyncError("RELEASE_BLOCKED", init.reason)
                    return SyncRunSummary(0, 0, "RELEASE_BLOCKED", init.reason)
                }
                is FirebaseInitResult.Ready -> Unit
            }

            if (FirebaseAuth.getInstance().currentUser == null) {
                val msg = "সিঙ্ক করতে আগে লগইন করুন।"
                statusStore.recordSyncError("UNAUTHENTICATED", msg)
                return SyncRunSummary(0, 0, "UNAUTHENTICATED", msg)
            }

            // Only upload rows produced by the payment parser (valid TrxID & positive amount).
            val unsynced = store.getUnsyncedPayments(limit = 100)
                .filter { it.trxId.isNotBlank() && it.amountTk > 0.0 }

            if (unsynced.isEmpty()) {
                statusStore.recordSyncSuccess()
                return SyncRunSummary(0, 0, null, null)
            }

            val syncedIds = ArrayList<String>()
            var failedCount = 0
            var firstFailure: FirestoreUploadResult.Failure? = null

            for (record in unsynced) {
                when (val res = sink.uploadPayment(record)) {
                    is FirestoreUploadResult.Success -> {
                        syncedIds.add(record.trxId)
                        statusStore.clearItemFailed(record.trxId)
                    }
                    is FirestoreUploadResult.Failure -> {
                        failedCount++
                        statusStore.markItemFailed(record.trxId)
                        if (firstFailure == null) {
                            firstFailure = res
                        }
                    }
                }
            }

            if (syncedIds.isNotEmpty()) {
                store.markSynced(syncedIds)
            }

            if (firstFailure == null) {
                statusStore.recordSyncSuccess()
            } else {
                statusStore.recordSyncError(firstFailure.errorCode, firstFailure.message)
            }

            return SyncRunSummary(
                uploadedCount = syncedIds.size,
                failedCount = failedCount,
                errorCode = firstFailure?.errorCode,
                errorMessage = firstFailure?.message
            )
        }

        fun enqueueOneTime(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<PaymentSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                ONE_TIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<PaymentSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
