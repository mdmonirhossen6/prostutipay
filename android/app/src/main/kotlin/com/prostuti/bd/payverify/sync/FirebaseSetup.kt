package com.prostuti.bd.payverify.sync

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.memoryCacheSettings
import com.prostuti.bd.payverify.BuildConfig

sealed class FirebaseInitResult {
    data class Ready(val usingEmulator: Boolean, val emulatorHost: String) : FirebaseInitResult()
    data class Blocked(val reason: String) : FirebaseInitResult()
}

object FirebaseSetup {
    private const val PREFS_NAME = "prostuti_firebase_prefs"
    private const val KEY_EMULATOR_HOST = "emulator_host"
    private const val DEMO_PROJECT_ID = "demo-prostuti"
    const val AUTH_EMULATOR_PORT = 9099
    const val FIRESTORE_EMULATOR_PORT = 8080

    @Volatile
    private var configuredEmulatorHost: String? = null

    fun isEmulatorBuild(): Boolean = BuildConfig.DEBUG && BuildConfig.USE_EMULATOR

    fun getEmulatorHost(context: Context): String {
        if (!isEmulatorBuild()) return ""
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_EMULATOR_HOST, null)?.trim()
        return if (saved.isNullOrEmpty()) BuildConfig.DEFAULT_EMULATOR_HOST else saved
    }

    /**
     * Saves emulator host in SharedPreferences. Returns true if Firebase was already
     * initialized with a different host and an app restart is required to apply it.
     */
    fun setEmulatorHost(context: Context, host: String): Boolean {
        if (!isEmulatorBuild()) return false
        val normalized = host.trim().ifEmpty { BuildConfig.DEFAULT_EMULATOR_HOST }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_EMULATOR_HOST, normalized).apply()
        val active = configuredEmulatorHost
        return active != null && active != normalized
    }

    @Synchronized
    fun ensureInitialized(context: Context): FirebaseInitResult {
        val appContext = context.applicationContext
        val app = try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            } else {
                FirebaseApp.getInstance()
            }
        } catch (t: Throwable) {
            null
        }

        if (app == null) {
            return FirebaseInitResult.Blocked(
                "Firebase কনফিগারেশন (google-services.json) পাওয়া যায়নি।"
            )
        }

        val projectId = app.options.projectId?.trim().orEmpty()

        // Hard constraint: release builds must refuse Firebase sync until a real google-services.json
        // is provided and must never use emulators.
        if (!BuildConfig.DEBUG) {
            if (projectId.isEmpty() || projectId == DEMO_PROJECT_ID) {
                return FirebaseInitResult.Blocked(
                    "রিলিজ বিল্ডে আসল google-services.json প্রয়োজন (demo-prostuti অনুমোদিত নয়)।"
                )
            }
            return FirebaseInitResult.Ready(usingEmulator = false, emulatorHost = "")
        }

        if (isEmulatorBuild()) {
            val host = getEmulatorHost(appContext)
            if (configuredEmulatorHost == null) {
                FirebaseAuth.getInstance().useEmulator(host, AUTH_EMULATOR_PORT)
                val firestore = FirebaseFirestore.getInstance()
                firestore.useEmulator(host, FIRESTORE_EMULATOR_PORT)
                // Use memory-only cache so writes fail immediately when emulator is unreachable
                // instead of succeeding silently from local persistence.
                firestore.firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(memoryCacheSettings {})
                }
                configuredEmulatorHost = host
            }
            return FirebaseInitResult.Ready(
                usingEmulator = true,
                emulatorHost = configuredEmulatorHost ?: host
            )
        }

        return FirebaseInitResult.Ready(usingEmulator = false, emulatorHost = "")
    }
}
