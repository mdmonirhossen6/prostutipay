import 'dart:async';
import 'package:flutter/services.dart';

class SyncStatusInfo {
  const SyncStatusInfo({
    this.lastSuccessMillis,
    this.lastErrorCode,
    this.lastErrorMessage,
    this.failedTrxIds = const <String>{},
  });

  factory SyncStatusInfo.fromMap(Map<Object?, Object?>? map) {
    if (map == null) return const SyncStatusInfo();
    final failedRaw = (map['failedTrxIds'] as List<Object?>?) ?? const <Object?>[];
    return SyncStatusInfo(
      lastSuccessMillis: (map['lastSuccessMillis'] as num?)?.toInt(),
      lastErrorCode: map['lastErrorCode'] as String?,
      lastErrorMessage: map['lastErrorMessage'] as String?,
      failedTrxIds: failedRaw.whereType<String>().map((e) => e.toUpperCase()).toSet(),
    );
  }

  final int? lastSuccessMillis;
  final String? lastErrorCode;
  final String? lastErrorMessage;
  final Set<String> failedTrxIds;
}

class VerifierStatus {
  const VerifierStatus({
    required this.smsGranted,
    required this.notificationGranted,
    required this.batteryOptimizationExempt,
    required this.serviceRunning,
    required this.sdkInt,
    this.isDebug = false,
    this.useEmulator = false,
    this.emulatorHost = '',
    this.firebaseBlockedReason,
    this.loggedIn = false,
    this.userEmail,
    this.deviceId = '',
    this.syncStatus = const SyncStatusInfo(),
  });

  factory VerifierStatus.fromMap(Map<Object?, Object?> map) {
    return VerifierStatus(
      smsGranted: map['smsGranted'] == true,
      notificationGranted: map['notificationGranted'] == true,
      batteryOptimizationExempt: map['batteryOptimizationExempt'] == true,
      serviceRunning: map['serviceRunning'] == true,
      sdkInt: (map['sdkInt'] as num?)?.toInt() ?? 0,
      isDebug: map['isDebug'] == true,
      useEmulator: map['useEmulator'] == true,
      emulatorHost: (map['emulatorHost'] as String?) ?? '',
      firebaseBlockedReason: map['firebaseBlockedReason'] as String?,
      loggedIn: map['loggedIn'] == true,
      userEmail: map['userEmail'] as String?,
      deviceId: (map['deviceId'] as String?) ?? '',
      syncStatus: SyncStatusInfo.fromMap(
        map['syncStatus'] as Map<Object?, Object?>?,
      ),
    );
  }

  final bool smsGranted;
  final bool notificationGranted;
  final bool batteryOptimizationExempt;
  final bool serviceRunning;
  final int sdkInt;
  final bool isDebug;
  final bool useEmulator;
  final String emulatorHost;
  final String? firebaseBlockedReason;
  final bool loggedIn;
  final String? userEmail;
  final String deviceId;
  final SyncStatusInfo syncStatus;

  bool get allPermissionsGranted =>
      smsGranted && notificationGranted && batteryOptimizationExempt;
}

class AuthResult {
  const AuthResult({required this.ok, this.email, this.message});

  factory AuthResult.fromMap(Map<Object?, Object?> map) {
    return AuthResult(
      ok: map['ok'] == true,
      email: map['email'] as String?,
      message: map['message'] as String?,
    );
  }

  final bool ok;
  final String? email;
  final String? message;
}

class SyncRunResult {
  const SyncRunResult({
    required this.uploadedCount,
    required this.failedCount,
    this.errorCode,
    this.errorMessage,
  });

  factory SyncRunResult.fromMap(Map<Object?, Object?> map) {
    return SyncRunResult(
      uploadedCount: (map['uploadedCount'] as num?)?.toInt() ?? 0,
      failedCount: (map['failedCount'] as num?)?.toInt() ?? 0,
      errorCode: map['errorCode'] as String?,
      errorMessage: map['errorMessage'] as String?,
    );
  }

  final int uploadedCount;
  final int failedCount;
  final String? errorCode;
  final String? errorMessage;
}

class EmulatorConfig {
  const EmulatorConfig({
    required this.isDebug,
    required this.useEmulator,
    required this.host,
  });

  factory EmulatorConfig.fromMap(Map<Object?, Object?> map) {
    return EmulatorConfig(
      isDebug: map['isDebug'] == true,
      useEmulator: map['useEmulator'] == true,
      host: (map['host'] as String?) ?? '127.0.0.1',
    );
  }

  final bool isDebug;
  final bool useEmulator;
  final String host;
}

class PaymentItem {
  const PaymentItem({
    required this.id,
    required this.trxId,
    required this.provider,
    required this.amountTk,
    required this.senderNumber,
    required this.smsTimeMillis,
    required this.receivedAtMillis,
    required this.rawBody,
    required this.senderAddress,
    required this.synced,
  });

  factory PaymentItem.fromMap(Map<Object?, Object?> map) {
    return PaymentItem(
      id: (map['id'] as num?)?.toInt() ?? 0,
      trxId: (map['trxId'] as String?) ?? '',
      provider: (map['provider'] as String?) ?? 'UNKNOWN',
      amountTk: (map['amountTk'] as num?)?.toDouble() ?? 0.0,
      senderNumber: map['senderNumber'] as String?,
      smsTimeMillis: (map['smsTimeMillis'] as num?)?.toInt(),
      receivedAtMillis: (map['receivedAtMillis'] as num?)?.toInt() ?? 0,
      rawBody: (map['rawBody'] as String?) ?? '',
      senderAddress: (map['senderAddress'] as String?) ?? '',
      synced: (map['synced'] as num?)?.toInt() ?? 0,
    );
  }

  final int id;
  final String trxId;
  final String provider;
  final double amountTk;
  final String? senderNumber;
  final int? smsTimeMillis;
  final int receivedAtMillis;
  final String rawBody;
  final String senderAddress;
  final int synced;

  int get effectiveTimeMillis => smsTimeMillis ?? receivedAtMillis;
}

class PaymentsSnapshot {
  const PaymentsSnapshot({
    required this.todayCount,
    required this.payments,
  });

  final int todayCount;
  final List<PaymentItem> payments;
}

class ParsedPreview {
  const ParsedPreview({
    required this.trxId,
    required this.provider,
    required this.amountTk,
    required this.senderNumber,
    required this.smsTimeMillis,
  });

  factory ParsedPreview.fromMap(Map<Object?, Object?> map) {
    return ParsedPreview(
      trxId: (map['trxId'] as String?) ?? '',
      provider: (map['provider'] as String?) ?? 'UNKNOWN',
      amountTk: (map['amountTk'] as num?)?.toDouble() ?? 0.0,
      senderNumber: map['senderNumber'] as String?,
      smsTimeMillis: (map['smsTimeMillis'] as num?)?.toInt(),
    );
  }

  final String trxId;
  final String provider;
  final double amountTk;
  final String? senderNumber;
  final int? smsTimeMillis;
}

class BackfillResult {
  const BackfillResult({
    required this.scanned,
    required this.inserted,
    required this.permissionMissing,
  });

  factory BackfillResult.fromMap(Map<Object?, Object?> map) {
    return BackfillResult(
      scanned: (map['scanned'] as num?)?.toInt() ?? 0,
      inserted: (map['inserted'] as num?)?.toInt() ?? 0,
      permissionMissing: map['permissionMissing'] == true,
    );
  }

  final int scanned;
  final int inserted;
  final bool permissionMissing;
}

class VerifierChannel {
  static const MethodChannel _method =
      MethodChannel('com.prostuti.bd.payverify/methods');
  static const EventChannel _events =
      EventChannel('com.prostuti.bd.payverify/events');

  Future<VerifierStatus> getStatus() async {
    final raw = await _method.invokeMethod<Map<Object?, Object?>>('getStatus');
    return VerifierStatus.fromMap(raw ?? const <Object?, Object?>{});
  }

  Future<bool> requestSmsPermissions() async {
    return await _method.invokeMethod<bool>('requestSmsPermissions') ?? false;
  }

  Future<bool> requestNotificationPermission() async {
    return await _method.invokeMethod<bool>('requestNotificationPermission') ??
        false;
  }

  Future<bool> requestBatteryOptimizationExemption() async {
    return await _method
            .invokeMethod<bool>('requestBatteryOptimizationExemption') ??
        false;
  }

  Future<bool> openAppSettings() async {
    return await _method.invokeMethod<bool>('openAppSettings') ?? false;
  }

  Future<bool> startService() async {
    return await _method.invokeMethod<bool>('startService') ?? false;
  }

  Future<bool> stopService() async {
    return await _method.invokeMethod<bool>('stopService') ?? false;
  }

  Future<PaymentsSnapshot> getPayments({int limit = 50}) async {
    final raw = await _method.invokeMethod<Map<Object?, Object?>>(
      'getPayments',
      <String, Object>{'limit': limit},
    );
    final todayCount = (raw?['todayCount'] as num?)?.toInt() ?? 0;
    final listRaw = (raw?['payments'] as List<Object?>?) ?? const <Object?>[];
    final items = listRaw
        .whereType<Map<Object?, Object?>>()
        .map(PaymentItem.fromMap)
        .toList();
    return PaymentsSnapshot(todayCount: todayCount, payments: items);
  }

  Future<BackfillResult> backfillInbox() async {
    final raw =
        await _method.invokeMethod<Map<Object?, Object?>>('backfillInbox');
    return BackfillResult.fromMap(raw ?? const <Object?, Object?>{});
  }

  Future<ParsedPreview?> testParse({
    required String senderAddress,
    required String body,
  }) async {
    final raw = await _method.invokeMethod<Map<Object?, Object?>>(
      'testParse',
      <String, Object>{
        'senderAddress': senderAddress,
        'body': body,
      },
    );
    if (raw == null) return null;
    return ParsedPreview.fromMap(raw);
  }

  Future<List<String>> getSenderFilters() async {
    final raw = await _method.invokeMethod<List<Object?>>('getSenderFilters');
    return (raw ?? const <Object?>[]).whereType<String>().toList();
  }

  Future<List<String>> setSenderFilters(List<String> filters) async {
    final raw = await _method.invokeMethod<List<Object?>>(
      'setSenderFilters',
      <String, Object>{'filters': filters},
    );
    return (raw ?? const <Object?>[]).whereType<String>().toList();
  }

  Future<List<String>> resetSenderFilters() async {
    final raw = await _method.invokeMethod<List<Object?>>('resetSenderFilters');
    return (raw ?? const <Object?>[]).whereType<String>().toList();
  }

  Future<AuthResult> signIn({
    required String email,
    required String password,
  }) async {
    final raw = await _method.invokeMethod<Map<Object?, Object?>>(
      'signIn',
      <String, Object>{'email': email, 'password': password},
    );
    return AuthResult.fromMap(raw ?? const <Object?, Object?>{});
  }

  Future<bool> signOut() async {
    return await _method.invokeMethod<bool>('signOut') ?? false;
  }

  Future<SyncRunResult> syncNow() async {
    final raw = await _method.invokeMethod<Map<Object?, Object?>>('syncNow');
    return SyncRunResult.fromMap(raw ?? const <Object?, Object?>{});
  }

  Future<EmulatorConfig> getEmulatorConfig() async {
    final raw =
        await _method.invokeMethod<Map<Object?, Object?>>('getEmulatorConfig');
    return EmulatorConfig.fromMap(raw ?? const <Object?, Object?>{});
  }

  Future<({String host, bool restartRequired})> setEmulatorHost(
      String host) async {
    final raw = await _method.invokeMethod<Map<Object?, Object?>>(
      'setEmulatorHost',
      <String, Object>{'host': host},
    );
    return (
      host: (raw?['host'] as String?) ?? '127.0.0.1',
      restartRequired: raw?['restartRequired'] == true,
    );
  }

  Future<({bool inserted, String trxId, String? message})> insertFakePayment({
    required String trxId,
    required double amountTk,
    required String provider,
    String? senderNumber,
  }) async {
    final raw = await _method.invokeMethod<Map<Object?, Object?>>(
      'insertFakePayment',
      <String, Object?>{
        'trxId': trxId,
        'amountTk': amountTk,
        'provider': provider,
        'senderNumber': senderNumber,
      },
    );
    return (
      inserted: raw?['inserted'] == true,
      trxId: (raw?['trxId'] as String?) ?? trxId,
      message: raw?['message'] as String?,
    );
  }

  Stream<PaymentItem> paymentEvents() {
    return _events
        .receiveBroadcastStream()
        .where((event) => event is Map<Object?, Object?>)
        .map((event) => PaymentItem.fromMap(event as Map<Object?, Object?>));
  }
}
