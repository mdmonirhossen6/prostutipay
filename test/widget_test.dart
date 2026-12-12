import 'dart:async';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:prostuti_pay_verifier/main.dart';
import 'package:prostuti_pay_verifier/services/verifier_channel.dart';

class _FakeVerifierChannel extends VerifierChannel {
  _FakeVerifierChannel({
    this.loggedIn = false,
    this.lastErrorCode,
    this.lastErrorMessage,
    this.failedTrxIds = const <String>{},
  });

  bool loggedIn;
  String? lastErrorCode;
  String? lastErrorMessage;
  Set<String> failedTrxIds;
  final List<Map<String, Object?>> insertedFakes = [];

  @override
  Future<VerifierStatus> getStatus() async => VerifierStatus(
        smsGranted: true,
        notificationGranted: true,
        batteryOptimizationExempt: true,
        serviceRunning: true,
        sdkInt: 34,
        isDebug: true,
        useEmulator: true,
        emulatorHost: '127.0.0.1',
        loggedIn: loggedIn,
        userEmail: loggedIn ? 'verifier@prostuti.test' : null,
        syncStatus: SyncStatusInfo(
          lastSuccessMillis: 1796455200000,
          lastErrorCode: lastErrorCode,
          lastErrorMessage: lastErrorMessage,
          failedTrxIds: failedTrxIds,
        ),
      );

  @override
  Future<PaymentsSnapshot> getPayments({int limit = 50}) async =>
      const PaymentsSnapshot(
        todayCount: 2,
        payments: [
          PaymentItem(
            id: 1,
            trxId: 'DL57F0G03D',
            provider: 'BKASH',
            amountTk: 139.00,
            senderNumber: '01608920854',
            smsTimeMillis: 1796455140000,
            receivedAtMillis: 1796455140000,
            rawBody: 'sample',
            senderAddress: 'bKash',
            synced: 0,
          ),
          PaymentItem(
            id: 2,
            trxId: '76ANLT5M',
            provider: 'NAGAD',
            amountTk: 160.00,
            senderNumber: '01572927339',
            smsTimeMillis: 1796455100000,
            receivedAtMillis: 1796455100000,
            rawBody: 'sample2',
            senderAddress: 'NAGAD',
            synced: 1,
          ),
        ],
      );

  @override
  Future<BackfillResult> backfillInbox() async => const BackfillResult(
        scanned: 2,
        inserted: 1,
        permissionMissing: false,
      );

  @override
  Future<List<String>> getSenderFilters() async =>
      const ['bkash', 'nagad', 'rocket', 'upay', '16216'];

  @override
  Future<EmulatorConfig> getEmulatorConfig() async => const EmulatorConfig(
        isDebug: true,
        useEmulator: true,
        host: '127.0.0.1',
      );

  @override
  Future<SyncRunResult> syncNow() async => const SyncRunResult(
        uploadedCount: 1,
        failedCount: 0,
      );

  @override
  Future<({bool inserted, String trxId, String? message})> insertFakePayment({
    required String trxId,
    required double amountTk,
    required String provider,
    String? senderNumber,
  }) async {
    insertedFakes.add({
      'trxId': trxId,
      'amountTk': amountTk,
      'provider': provider,
      'senderNumber': senderNumber,
    });
    return (inserted: true, trxId: trxId, message: null);
  }

  @override
  Stream<PaymentItem> paymentEvents() => const Stream<PaymentItem>.empty();
}

void main() {
  testWidgets(
      'renders emulator banner, login state, sync button, badges, and payments',
      (WidgetTester tester) async {
    await tester.pumpWidget(
      ProstutiPayVerifierApp(
        channel: _FakeVerifierChannel(
          loggedIn: true,
          failedTrxIds: const {},
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Prostuti Pay Verifier'), findsOneWidget);
    expect(find.textContaining('EMULATOR MODE'), findsOneWidget);
    expect(find.text('verifier@prostuti.test'), findsOneWidget);
    expect(find.text('লগআউট'), findsOneWidget);
    expect(find.text('এখনই সিঙ্ক করুন'), findsOneWidget);
    expect(find.text('আজকের পেমেন্ট: 2'), findsOneWidget);

    await tester.scrollUntilVisible(
      find.text('76ANLT5M'),
      200,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('DL57F0G03D'), findsOneWidget);
    expect(find.text('76ANLT5M'), findsOneWidget);
    expect(find.text('pending'), findsOneWidget);
    expect(find.text('synced'), findsOneWidget);
  });

  testWidgets('renders Bangla permission-denied message and failed badge',
      (WidgetTester tester) async {
    await tester.pumpWidget(
      ProstutiPayVerifierApp(
        channel: _FakeVerifierChannel(
          loggedIn: true,
          lastErrorCode: 'PERMISSION_DENIED',
          lastErrorMessage: 'permission-denied',
          failedTrxIds: const {'DL57F0G03D'},
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.textContaining('permission-denied'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('failed'),
      200,
      scrollable: find.byType(Scrollable).first,
    );
    expect(find.text('failed'), findsOneWidget);
  });

  testWidgets('test tab inserts fake payment in debug mode',
      (WidgetTester tester) async {
    final channel = _FakeVerifierChannel();
    await tester.pumpWidget(ProstutiPayVerifierApp(channel: channel));
    await tester.pumpAndSettle();

    await tester.tap(find.text('টেস্ট'));
    await tester.pumpAndSettle();

    await tester.scrollUntilVisible(
      find.text('Insert fake payment'),
      200,
      scrollable: find.byType(Scrollable).last,
    );
    await tester.tap(find.text('Insert fake payment'));
    await tester.pumpAndSettle();

    expect(channel.insertedFakes.length, 1);
  });
}
