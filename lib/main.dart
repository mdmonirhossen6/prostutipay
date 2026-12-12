import 'dart:async';
import 'package:flutter/material.dart';
import 'screens/home_screen.dart';
import 'screens/login_screen.dart';
import 'screens/permissions_screen.dart';
import 'screens/settings_screen.dart';
import 'screens/test_parser_screen.dart';
import 'services/verifier_channel.dart';

void main() {
  runApp(const ProstutiPayVerifierApp());
}

class ProstutiPayVerifierApp extends StatelessWidget {
  const ProstutiPayVerifierApp({super.key, this.channel});

  final VerifierChannel? channel;

  @override
  Widget build(BuildContext context) {
    const seed = Color(0xFF0F766E);
    return MaterialApp(
      title: 'Prostuti Pay Verifier',
      debugShowCheckedModeBanner: false,
      themeMode: ThemeMode.system,
      theme: ThemeData(
        useMaterial3: true,
        colorScheme: ColorScheme.fromSeed(
          seedColor: seed,
          brightness: Brightness.light,
        ),
      ),
      darkTheme: ThemeData(
        useMaterial3: true,
        colorScheme: ColorScheme.fromSeed(
          seedColor: seed,
          brightness: Brightness.dark,
        ),
      ),
      home: VerifierShell(channel: channel ?? VerifierChannel()),
    );
  }
}

class VerifierShell extends StatefulWidget {
  const VerifierShell({super.key, required this.channel});

  final VerifierChannel channel;

  @override
  State<VerifierShell> createState() => _VerifierShellState();
}

class _VerifierShellState extends State<VerifierShell> {
  int _selectedIndex = 0;
  VerifierStatus? _status;
  PaymentsSnapshot _snapshot = const PaymentsSnapshot(
    todayCount: 0,
    payments: <PaymentItem>[],
  );
  bool _loading = true;
  bool _backfilling = false;
  bool _syncing = false;
  StreamSubscription<PaymentItem>? _eventSub;

  @override
  void initState() {
    super.initState();
    _eventSub = widget.channel.paymentEvents().listen((_) {
      _refreshAll(runBackfill: false);
    });
    _initializeOnLaunch();
  }

  @override
  void dispose() {
    _eventSub?.cancel();
    super.dispose();
  }

  Future<void> _initializeOnLaunch() async {
    await _refreshStatusAndService();
    if (_status?.smsGranted == true) {
      await _runBackfill(showFeedback: false);
    }
    await _loadPayments();
  }

  Future<void> _refreshStatusAndService() async {
    try {
      final status = await widget.channel.getStatus();
      if (status.smsGranted && !status.serviceRunning) {
        await widget.channel.startService();
      }
      final refreshed = await widget.channel.getStatus();
      if (!mounted) return;
      setState(() => _status = refreshed);
    } catch (_) {
      // Ignore during non-Android widget tests if channel isn't mocked fully.
    }
  }

  Future<void> _loadPayments() async {
    if (mounted) setState(() => _loading = true);
    try {
      final data = await widget.channel.getPayments(limit: 50);
      if (!mounted) return;
      setState(() => _snapshot = data);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _refreshAll({bool runBackfill = false}) async {
    await _refreshStatusAndService();
    if (runBackfill) {
      await _runBackfill(showFeedback: true);
    }
    await _loadPayments();
  }

  Future<void> _runBackfill({required bool showFeedback}) async {
    if (_backfilling) return;
    setState(() => _backfilling = true);
    try {
      final result = await widget.channel.backfillInbox();
      await _loadPayments();
      if (!mounted || !showFeedback) return;
      final message = result.permissionMissing
          ? 'SMS অনুমতি না থাকায় ইনবক্স পড়া যায়নি।'
          : 'স্ক্যান: ${result.scanned}টি SMS, নতুন যোগ হয়েছে: ${result.inserted}টি';
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message)),
      );
    } finally {
      if (mounted) setState(() => _backfilling = false);
    }
  }

  Future<void> _startService() async {
    await widget.channel.startService();
    await _refreshStatusAndService();
  }

  Future<void> _openLogin() async {
    final loggedIn = await Navigator.of(context).push<bool>(
      MaterialPageRoute(
        builder: (_) => LoginScreen(
          channel: widget.channel,
          useEmulator: _status?.useEmulator ?? false,
        ),
      ),
    );
    if (loggedIn == true && mounted) {
      await _refreshAll(runBackfill: false);
    }
  }

  Future<void> _logout() async {
    await widget.channel.signOut();
    await _refreshStatusAndService();
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('লগআউট সম্পন্ন হয়েছে')),
    );
  }

  Future<void> _syncNow() async {
    if (_syncing) return;
    setState(() => _syncing = true);
    try {
      final res = await widget.channel.syncNow();
      await _refreshAll(runBackfill: false);
      if (!mounted) return;
      final String msg;
      if (res.errorCode == 'PERMISSION_DENIED') {
        msg = 'অনুমতি নেই (permission-denied): Firestore rules বা verifier claim পরীক্ষা করুন।';
      } else if (res.errorCode == 'OFFLINE') {
        msg = 'অফলাইন: ইন্টারনেট বা এমুলেটর সংযোগ পাওয়া যাচ্ছে না।';
      } else if (res.errorMessage != null) {
        msg = res.errorMessage!;
      } else if (res.uploadedCount == 0) {
        msg = 'সব পেমেন্ট আগেই সিঙ্ক করা হয়েছে।';
      } else {
        msg = '${res.uploadedCount}টি পেমেন্ট Firestore-এ সিঙ্ক হয়েছে।';
      }
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(msg)),
      );
    } finally {
      if (mounted) setState(() => _syncing = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final pages = <Widget>[
      HomeScreen(
        status: _status,
        snapshot: _snapshot,
        loading: _loading,
        backfilling: _backfilling,
        syncing: _syncing,
        onRefresh: () => _refreshAll(runBackfill: false),
        onBackfill: () => _runBackfill(showFeedback: true),
        onSyncNow: _syncNow,
        onStartService: _startService,
        onGoToPermissions: () => setState(() => _selectedIndex = 2),
        onLogin: _openLogin,
        onLogout: _logout,
      ),
      TestParserScreen(channel: widget.channel),
      PermissionsScreen(
        channel: widget.channel,
        status: _status,
        onStatusChanged: () => _refreshAll(runBackfill: false),
      ),
      SettingsScreen(channel: widget.channel),
    ];

    return Scaffold(
      appBar: AppBar(
        title: const Text('Prostuti Pay Verifier'),
      ),
      body: IndexedStack(
        index: _selectedIndex,
        children: pages,
      ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _selectedIndex,
        onDestinationSelected: (index) => setState(() => _selectedIndex = index),
        destinations: const [
          NavigationDestination(
            icon: Icon(Icons.payments_outlined),
            selectedIcon: Icon(Icons.payments),
            label: 'হোম',
          ),
          NavigationDestination(
            icon: Icon(Icons.science_outlined),
            selectedIcon: Icon(Icons.science),
            label: 'টেস্ট',
          ),
          NavigationDestination(
            icon: Icon(Icons.verified_user_outlined),
            selectedIcon: Icon(Icons.verified_user),
            label: 'অনুমতি',
          ),
          NavigationDestination(
            icon: Icon(Icons.tune_outlined),
            selectedIcon: Icon(Icons.tune),
            label: 'সেটিংস',
          ),
        ],
      ),
    );
  }
}
