package com.prostuti.bd.payverify

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.FirebaseNetworkException
import com.prostuti.bd.payverify.data.PaymentDbHelper
import com.prostuti.bd.payverify.filter.SenderFilterStore
import com.prostuti.bd.payverify.model.PaymentProvider
import com.prostuti.bd.payverify.model.PaymentRecord
import com.prostuti.bd.payverify.parser.SmsParser
import com.prostuti.bd.payverify.service.VerifierForegroundService
import com.prostuti.bd.payverify.sink.LocalSink
import com.prostuti.bd.payverify.sms.InboxBackfill
import com.prostuti.bd.payverify.sms.PaymentEventBus
import com.prostuti.bd.payverify.sync.DeviceIdProvider
import com.prostuti.bd.payverify.sync.FirebaseInitResult
import com.prostuti.bd.payverify.sync.FirebaseSetup
import com.prostuti.bd.payverify.sync.HeartbeatWorker
import com.prostuti.bd.payverify.sync.PaymentSyncWorker
import com.prostuti.bd.payverify.sync.SyncStatusStore
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

class MainActivity : FlutterActivity() {
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var pendingSmsResult: MethodChannel.Result? = null
    private var pendingNotifResult: MethodChannel.Result? = null
    private var eventListener: ((PaymentRecord) -> Unit)? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        FirebaseSetup.ensureInitialized(applicationContext)
        PaymentSyncWorker.schedulePeriodic(applicationContext)
        HeartbeatWorker.schedulePeriodic(applicationContext)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, METHOD_CHANNEL)
            .setMethodCallHandler(::onMethodCall)

        EventChannel(flutterEngine.dartExecutor.binaryMessenger, EVENT_CHANNEL)
            .setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                    detachEventListener()
                    if (events == null) return
                    val listener: (PaymentRecord) -> Unit = { record ->
                        events.success(record.toChannelMap())
                    }
                    eventListener = listener
                    PaymentEventBus.addListener(listener)
                }

                override fun onCancel(arguments: Any?) {
                    detachEventListener()
                }
            })
    }

    override fun onDestroy() {
        detachEventListener()
        ioScope.cancel()
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun detachEventListener() {
        eventListener?.let {
            PaymentEventBus.removeListener(it)
            eventListener = null
        }
    }

    private fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "getStatus" -> result.success(buildStatusMap())
            "requestSmsPermissions" -> handleRequestSmsPermissions(result)
            "requestNotificationPermission" -> handleRequestNotificationPermission(result)
            "requestBatteryOptimizationExemption" -> result.success(openBatteryOptimizationPrompt())
            "openAppSettings" -> result.success(openAppDetailsSettings())
            "startService" -> {
                VerifierForegroundService.start(this)
                result.success(true)
            }
            "stopService" -> {
                VerifierForegroundService.stop(this)
                result.success(true)
            }
            "getPayments" -> {
                val limit = call.argument<Int>("limit") ?: 50
                ioExecutor.execute {
                    val db = PaymentDbHelper(applicationContext)
                    val payments = db.getLatestPayments(limit).map { it.toChannelMap() }
                    val todayCount = db.getTodayCount(startOfTodayMillis())
                    mainHandler.post {
                        result.success(
                            mapOf(
                                "todayCount" to todayCount,
                                "payments" to payments
                            )
                        )
                    }
                }
            }
            "backfillInbox" -> {
                ioExecutor.execute {
                    val backfillResult = InboxBackfill(applicationContext).runLast48Hours()
                    mainHandler.post {
                        result.success(backfillResult.toChannelMap())
                    }
                }
            }
            "testParse" -> {
                val sender = call.argument<String>("senderAddress") ?: ""
                val body = call.argument<String>("body") ?: ""
                val parsed = SmsParser.parse(sender, body, System.currentTimeMillis())
                result.success(parsed?.toChannelMap())
            }
            "getSenderFilters" -> {
                result.success(SenderFilterStore(applicationContext).getSenders())
            }
            "setSenderFilters" -> {
                val filters = call.argument<List<String>>("filters") ?: emptyList()
                result.success(SenderFilterStore(applicationContext).setSenders(filters))
            }
            "resetSenderFilters" -> {
                result.success(SenderFilterStore(applicationContext).resetToDefault())
            }
            "signIn" -> handleSignIn(call, result)
            "signOut" -> handleSignOut(result)
            "syncNow" -> handleSyncNow(result)
            "getEmulatorConfig" -> {
                result.success(
                    mapOf(
                        "isDebug" to BuildConfig.DEBUG,
                        "useEmulator" to FirebaseSetup.isEmulatorBuild(),
                        "host" to FirebaseSetup.getEmulatorHost(applicationContext)
                    )
                )
            }
            "setEmulatorHost" -> {
                val host = call.argument<String>("host") ?: ""
                val restartRequired = FirebaseSetup.setEmulatorHost(applicationContext, host)
                result.success(
                    mapOf(
                        "host" to FirebaseSetup.getEmulatorHost(applicationContext),
                        "restartRequired" to restartRequired
                    )
                )
            }
            "insertFakePayment" -> handleInsertFakePayment(call, result)
            else -> result.notImplemented()
        }
    }

    private fun hasSmsPermissions(): Boolean {
        val receiveGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
        val readGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
        return receiveGranted && readGranted
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun isBatteryOptimizationExempt(): Boolean {
        val powerManager = getSystemService(POWER_SERVICE) as? PowerManager ?: return false
        return powerManager.isIgnoringBatteryOptimizations(packageName)
    }

    private fun buildStatusMap(): Map<String, Any?> {
        val initResult = FirebaseSetup.ensureInitialized(applicationContext)
        val user = if (initResult is FirebaseInitResult.Ready) {
            FirebaseAuth.getInstance().currentUser
        } else {
            null
        }
        val syncStatus = SyncStatusStore(applicationContext).toStatusMap()
        return mapOf(
            "smsGranted" to hasSmsPermissions(),
            "notificationGranted" to hasNotificationPermission(),
            "batteryOptimizationExempt" to isBatteryOptimizationExempt(),
            "serviceRunning" to VerifierForegroundService.isRunning,
            "sdkInt" to Build.VERSION.SDK_INT,
            "isDebug" to BuildConfig.DEBUG,
            "useEmulator" to FirebaseSetup.isEmulatorBuild(),
            "emulatorHost" to FirebaseSetup.getEmulatorHost(applicationContext),
            "firebaseBlockedReason" to (initResult as? FirebaseInitResult.Blocked)?.reason,
            "loggedIn" to (user != null),
            "userEmail" to user?.email,
            "deviceId" to DeviceIdProvider.getDeviceId(applicationContext),
            "syncStatus" to syncStatus
        )
    }

    private fun handleSignIn(call: MethodCall, result: MethodChannel.Result) {
        val email = (call.argument<String>("email") ?: "").trim()
        val password = call.argument<String>("password") ?: ""
        if (email.isEmpty() || password.isEmpty()) {
            result.success(mapOf("ok" to false, "message" to "ইমেইল এবং পাসওয়ার্ড দিন।"))
            return
        }

        ioScope.launch {
            val initResult = FirebaseSetup.ensureInitialized(applicationContext)
            if (initResult is FirebaseInitResult.Blocked) {
                mainHandler.post {
                    result.success(mapOf("ok" to false, "message" to initResult.reason))
                }
                return@launch
            }
            try {
                val authResult = FirebaseAuth.getInstance()
                    .signInWithEmailAndPassword(email, password)
                    .await()
                PaymentSyncWorker.enqueueOneTime(applicationContext)
                HeartbeatWorker.enqueueOneTime(applicationContext)
                mainHandler.post {
                    result.success(
                        mapOf(
                            "ok" to true,
                            "email" to authResult.user?.email
                        )
                    )
                }
            } catch (e: FirebaseAuthInvalidUserException) {
                mainHandler.post {
                    result.success(mapOf("ok" to false, "message" to "এই ইমেইলে কোনো অ্যাকাউন্ট পাওয়া যায়নি।"))
                }
            } catch (e: FirebaseAuthInvalidCredentialsException) {
                mainHandler.post {
                    result.success(mapOf("ok" to false, "message" to "ইমেইল বা পাসওয়ার্ড সঠিক নয়।"))
                }
            } catch (e: FirebaseNetworkException) {
                mainHandler.post {
                    result.success(mapOf("ok" to false, "message" to "নেটওয়ার্ক বা এমুলেটর সংযোগ পাওয়া যাচ্ছে না (offline)।"))
                }
            } catch (t: Throwable) {
                mainHandler.post {
                    result.success(
                        mapOf(
                            "ok" to false,
                            "message" to (t.localizedMessage ?: "লগইন ব্যর্থ হয়েছে।")
                        )
                    )
                }
            }
        }
    }

    private fun handleSignOut(result: MethodChannel.Result) {
        val initResult = FirebaseSetup.ensureInitialized(applicationContext)
        if (initResult is FirebaseInitResult.Ready) {
            FirebaseAuth.getInstance().signOut()
        }
        result.success(true)
    }

    private fun handleSyncNow(result: MethodChannel.Result) {
        ioScope.launch {
            val summary = PaymentSyncWorker.runSync(applicationContext)
            HeartbeatWorker.sendHeartbeat(applicationContext)
            mainHandler.post {
                result.success(summary.toChannelMap())
            }
        }
    }

    private fun handleInsertFakePayment(call: MethodCall, result: MethodChannel.Result) {
        if (!BuildConfig.DEBUG) {
            result.error("FORBIDDEN", "Insert fake payment is debug-only.", null)
            return
        }
        val rawTrxId = (call.argument<String>("trxId") ?: "").trim().uppercase(Locale.US)
        val amountTk = call.argument<Double>("amountTk") ?: 0.0
        val providerName = (call.argument<String>("provider") ?: "BKASH").trim().uppercase(Locale.US)
        val senderNumber = call.argument<String>("senderNumber")?.trim()?.takeIf { it.isNotEmpty() }

        if (rawTrxId.isEmpty() || amountTk <= 0.0) {
            result.success(mapOf("inserted" to false, "message" to "সঠিক TrxID এবং পরিমাণ দিন।"))
            return
        }

        val provider = try {
            PaymentProvider.valueOf(providerName)
        } catch (_: IllegalArgumentException) {
            PaymentProvider.UNKNOWN
        }

        val now = System.currentTimeMillis()
        val rawText = "DEBUG FAKE SMS: Received Tk $amountTk from ${senderNumber ?: "N/A"}. TrxID $rawTrxId"
        val record = PaymentRecord(
            trxId = rawTrxId,
            provider = provider,
            amountTk = amountTk,
            senderNumber = senderNumber,
            smsTimeMillis = now,
            receivedAtMillis = now,
            rawBody = rawText,
            senderAddress = provider.name,
            synced = 0
        )

        ioExecutor.execute {
            val sink = LocalSink(PaymentDbHelper(applicationContext)) { insertedRecord ->
                PaymentEventBus.emit(insertedRecord)
                PaymentSyncWorker.enqueueOneTime(applicationContext)
            }
            val inserted = sink.onPayment(record)
            mainHandler.post {
                result.success(
                    mapOf(
                        "inserted" to inserted,
                        "trxId" to rawTrxId
                    )
                )
            }
        }
    }

    private fun handleRequestSmsPermissions(result: MethodChannel.Result) {
        if (hasSmsPermissions()) {
            result.success(true)
            return
        }
        pendingSmsResult?.success(false)
        pendingSmsResult = result
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS),
            REQ_SMS_PERMISSIONS
        )
    }

    private fun handleRequestNotificationPermission(result: MethodChannel.Result) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hasNotificationPermission()) {
            result.success(true)
            return
        }
        pendingNotifResult?.success(false)
        pendingNotifResult = result
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
            REQ_NOTIFICATION_PERMISSION
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQ_SMS_PERMISSIONS -> {
                val res = pendingSmsResult
                pendingSmsResult = null
                res?.success(hasSmsPermissions())
            }
            REQ_NOTIFICATION_PERMISSION -> {
                val res = pendingNotifResult
                pendingNotifResult = null
                res?.success(hasNotificationPermission())
            }
        }
    }

    @SuppressLint("BatteryLife")
    private fun openBatteryOptimizationPrompt(): Boolean {
        if (isBatteryOptimizationExempt()) return true
        return try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
            true
        } catch (_: Throwable) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun openAppDetailsSettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun startOfTodayMillis(): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    companion object {
        private const val METHOD_CHANNEL = "com.prostuti.bd.payverify/methods"
        private const val EVENT_CHANNEL = "com.prostuti.bd.payverify/events"
        private const val REQ_SMS_PERMISSIONS = 1001
        private const val REQ_NOTIFICATION_PERMISSION = 1002
    }
}
