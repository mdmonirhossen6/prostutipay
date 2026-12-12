package com.prostuti.bd.payverify.sync

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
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
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.prostuti.bd.payverify.BuildConfig
import com.prostuti.bd.payverify.data.PaymentDbHelper
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class HeartbeatWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ok = sendHeartbeat(applicationContext)
        return if (ok) Result.success() else Result.retry()
    }

    companion object {
        private const val COLLECTION_VERIFIER_STATUS = "verifier_status"
        private const val ONE_TIME_WORK_NAME = "prostuti_heartbeat_one_time"
        private const val PERIODIC_WORK_NAME = "prostuti_heartbeat_periodic"

        suspend fun sendHeartbeat(context: Context): Boolean {
            val appContext = context.applicationContext
            if (FirebaseSetup.ensureInitialized(appContext) !is FirebaseInitResult.Ready) {
                return false
            }
            if (FirebaseAuth.getInstance().currentUser == null) {
                return true
            }

            val deviceId = DeviceIdProvider.getDeviceId(appContext)
            val battery = readBatteryPercent(appContext)
            val pendingUploads = PaymentDbHelper(appContext).getUnsyncedCount()
            val payload = hashMapOf(
                "lastSeen" to FieldValue.serverTimestamp(),
                "battery" to battery,
                "pendingUploads" to pendingUploads,
                "appVersion" to BuildConfig.VERSION_NAME
            )

            return try {
                FirebaseFirestore.getInstance()
                    .collection(COLLECTION_VERIFIER_STATUS)
                    .document(deviceId)
                    .set(payload, SetOptions.merge())
                    .await()
                true
            } catch (_: Throwable) {
                false
            }
        }

        private fun readBatteryPercent(context: Context): Int {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val prop = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            if (prop != null && prop in 0..100) {
                return prop
            }
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) {
                return ((level * 100f) / scale).toInt().coerceIn(0, 100)
            }
            return -1
        }

        fun enqueueOneTime(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<HeartbeatWorker>()
                .setConstraints(constraints)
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

            val request = PeriodicWorkRequestBuilder<HeartbeatWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
