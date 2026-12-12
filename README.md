# Prostuti Pay Verifier

Android-only Flutter app (`com.prostuti.bd.payverify`) for sideloading on the admin's phone to capture, parse, store locally, and sync incoming mobile-banking payment SMS to Cloud Firestore.

- **Debug builds** connect exclusively to the local Firebase Emulator Suite (`demo-prostuti`, Auth `9099`, Firestore `8080`) using `android/app/src/debug/google-services.json` and a debug-only `network_security_config.xml`.
- **Release builds** refuse to build without a real `android/app/google-services.json` (or `android/app/src/release/google-services.json`) and refuse to run Firebase sync if `project_id` is `demo-prostuti` or missing.

## Architecture

- **Native Kotlin Core** (`android/app/src/main/kotlin/com/prostuti/bd/payverify/`):
  - `sms/SmsReceiver.kt`: Manifest-registered `SMS_RECEIVED` `BroadcastReceiver` (works even when the Flutter UI is closed).
  - `filter/SenderFilter.kt`: Case-insensitive sender-address filter (`bkash`, `nagad`, `rocket`, `upay`, `16216` by default; editable in Settings).
  - `parser/SmsParser.kt`: Pure Kotlin `ProviderParser` list (`BkashParser`, `NagadParser`, `GenericLabelParser`) supporting bKash, Nagad, NPSB (no sender number), and label/comma variants while ignoring outgoing, cash-out, OTP, and promo SMS.
  - `data/PaymentDbHelper.kt`: SQLite `payments` table (`trxId` UNIQUE normalized uppercase/trimmed, `insert-or-ignore`, `synced` flag).
  - `sink/FirestoreSink.kt`: Create-only `PaymentSink` implementation writing `sms_payments/{TRXID}` (treats already-existing docs as success without overwriting).
  - `sync/PaymentSyncWorker.kt`: WorkManager `CoroutineWorker` (`NetworkType.CONNECTED`, exponential backoff) triggered on each insert + 15-minute periodic sync for `synced = 0` rows; marks `synced = 1` only after confirmed Firestore success.
  - `sync/HeartbeatWorker.kt`: 15-minute periodic WorkManager job writing `verifier_status/{deviceId}` (`lastSeen`, `battery`, `pendingUploads`, `appVersion`).
  - `sync/FirebaseSetup.kt`: Debug/release guard + emulator wiring (`useEmulator` for Auth `9099` and Firestore `8080`, host configurable in Settings).
  - `service/VerifierForegroundService.kt` & `service/BootReceiver.kt`: Low-priority persistent notification (`"Verifier চলছে"`) and auto-restart on boot.
  - `sms/InboxBackfill.kt`: Scans `content://sms/inbox` for the last 48 hours on app launch and on demand.
- **Flutter UI** (`lib/`): Communicates with native Kotlin over `MethodChannel` (`com.prostuti.bd.payverify/methods`) and `EventChannel` (`com.prostuti.bd.payverify/events`), showing `EMULATOR MODE` banner (debug), login/logout state, per-item sync badges (`pending` / `synced` / `failed`), `"এখনই সিঙ্ক করুন"`, last sync time, Bangla error messages, and debug-only fake payment insertion.

## Local end-to-end test

### 1. Start Firebase Emulator Suite & seed from the Prostuti repo

In the **Prostuti** backend repository, follow its README `"Local end-to-end test"` section to start the emulators (Auth `9099`, Firestore `8080`, UI `4000`) for project `demo-prostuti` and seed the verifier account (`verifier@prostuti.test` / `verifier123` with the `verifier: true` custom claim):

```powershell
# In the Prostuti backend repo:
firebase emulators:start --project demo-prostuti
# And in another terminal, run the Prostuti repo seed script so
# verifier@prostuti.test / verifier123 exists with custom claim { verifier: true }.
```

### 2. Forward ports (USB device) or set emulator host (Android Emulator)

- **Physical Android phone via USB** (default host `127.0.0.1`):
  ```powershell
  adb reverse tcp:8080 tcp:8080
  adb reverse tcp:9099 tcp:9099
  ```
- **Android Emulator (AVD)**:
  Open the **সেটিংস** tab in the app and set **Emulator Host** to `10.0.2.2` (then restart the app if Firebase was already initialized).

### 3. Build and install the debug APK

```powershell
flutter build apk --debug
adb install -r build/app/outputs/flutter-apk/app-debug.apk
```

### 4. Login and test payment sync

1. Open **Prostuti Pay Verifier**. Confirm the amber **`EMULATOR MODE`** banner is visible at the top of the **হোম** tab.
2. Tap **লগইন করুন** and sign in with `verifier@prostuti.test` / `verifier123` (or tap **এমুলেটর ডেমো অ্যাকাউন্ট পূরণ করুন** in debug builds).
3. Trigger a payment:
   - **Without real SMS (debug-only)**: Open the **টেস্ট** tab, scroll to **ডামি পেমেন্ট টেস্ট (Debug Only)**, enter/leave TrxID, amount, provider (`BKASH` / `NAGAD`), and optional number, then tap **Insert fake payment**.
   - **With real SMS**: Send **৳10** via bKash or Nagad to the phone.
4. Return to **হোম** (or tap **এখনই সিঙ্ক করুন**): the payment badge should change from `pending` to `synced`, and **সর্বশেষ সিঙ্ক** will update.

### 5. Verify in Emulator UI (`http://localhost:4000`)

Open `http://localhost:4000/firestore` in your browser and verify:
- **`sms_payments/{TRXID}`** (doc ID = uppercase trimmed TrxID):
  - `trxId`: normalized TrxID
  - `provider`: `'BKASH' | 'NAGAD' | 'UNKNOWN'`
  - `amount`: number (taka)
  - `senderNumber`: string or `null`
  - `smsTime`: Timestamp or `null`
  - `rawText`: full SMS body
  - `deviceId`: device identifier string
  - `uploadedAt`: server timestamp
  - `status`: `'unmatched'`
  - `matchedRequestId`: `null`
- **`verifier_status/{deviceId}`**:
  - `lastSeen`: server timestamp
  - `battery`: integer percentage (`0`–`100`)
  - `pendingUploads`: integer count of `synced = 0` rows
  - `appVersion`: app version string

## Required Firestore Security Rules

The Prostuti backend `firestore.rules` must grant the `verifier` custom claim create-only access on `sms_payments` and write access on `verifier_status`:

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    function isVerifier() {
      return request.auth != null && request.auth.token.verifier == true;
    }

    // Create-only for incoming SMS payments; never allow client overwrites or deletes.
    // (Allowing `get` lets the app skip existing docs cleanly; `FirestoreSink` also
    // handles `create`-only rules by falling back to `set` if `get` is denied.)
    match /sms_payments/{trxId} {
      allow get, create: if isVerifier()
        && request.resource.data.trxId == trxId
        && request.resource.data.status == 'unmatched'
        && request.resource.data.matchedRequestId == null;
      allow update, delete: if false;
    }

    // Device heartbeat status documents.
    match /verifier_status/{deviceId} {
      allow write: if isVerifier();
    }
  }
}
```

## Release Build

Release builds require a real `android/app/google-services.json` (or `android/app/src/release/google-services.json`). Without it, `assembleRelease` fails loudly at build time.

```powershell
flutter build apk --release
```

## Running Automated Tests

```powershell
# Flutter static analysis & widget tests
flutter analyze
flutter test

# Kotlin JVM unit tests (includes FirestorePaymentMapperTest)
cd android
.\gradlew.bat testDebugUnitTest

# Emulator-based Android instrumentation test (requires running emulators + adb reverse)
.\gradlew.bat connectedDebugAndroidTest
```
