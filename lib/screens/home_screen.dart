import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../services/verifier_channel.dart';
import '../widgets/payment_widgets.dart';

class HomeScreen extends StatelessWidget {
  const HomeScreen({
    super.key,
    required this.status,
    required this.snapshot,
    required this.loading,
    required this.backfilling,
    required this.syncing,
    required this.onRefresh,
    required this.onBackfill,
    required this.onSyncNow,
    required this.onStartService,
    required this.onGoToPermissions,
    required this.onLogin,
    required this.onLogout,
  });

  final VerifierStatus? status;
  final PaymentsSnapshot snapshot;
  final bool loading;
  final bool backfilling;
  final bool syncing;
  final Future<void> Function() onRefresh;
  final Future<void> Function() onBackfill;
  final Future<void> Function() onSyncNow;
  final Future<void> Function() onStartService;
  final VoidCallback onGoToPermissions;
  final Future<void> Function() onLogin;
  final Future<void> Function() onLogout;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final currentStatus = status;
    final permsOk = currentStatus?.allPermissionsGranted ?? false;
    final serviceRunning = currentStatus?.serviceRunning ?? false;
    final loggedIn = currentStatus?.loggedIn ?? false;
    final syncStatus = currentStatus?.syncStatus ?? const SyncStatusInfo();
    final showEmulatorBanner =
        kDebugMode && (currentStatus?.useEmulator ?? false);

    return RefreshIndicator(
      onRefresh: onRefresh,
      child: ListView(
        padding: const EdgeInsets.all(16),
        physics: const AlwaysScrollableScrollPhysics(),
        children: [
          if (showEmulatorBanner)
            Container(
              width: double.infinity,
              margin: const EdgeInsets.only(bottom: 12),
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
              decoration: BoxDecoration(
                color: Colors.amber.shade100,
                borderRadius: BorderRadius.circular(10),
                border: Border.all(color: Colors.amber.shade700),
              ),
              child: Row(
                children: [
                  Icon(Icons.bug_report, color: Colors.amber.shade900, size: 20),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      'EMULATOR MODE (${currentStatus?.emulatorHost}:8080 / 9099)',
                      style: TextStyle(
                        color: Colors.amber.shade900,
                        fontWeight: FontWeight.bold,
                        fontSize: 13,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          if (currentStatus?.firebaseBlockedReason != null)
            Card(
              color: scheme.errorContainer,
              margin: const EdgeInsets.only(bottom: 12),
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Row(
                  children: [
                    Icon(Icons.block, color: scheme.onErrorContainer),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Text(
                        currentStatus!.firebaseBlockedReason!,
                        style: TextStyle(color: scheme.onErrorContainer),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Icon(
                        loggedIn ? Icons.cloud_done : Icons.cloud_off,
                        color: loggedIn ? Colors.green : scheme.onSurfaceVariant,
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              loggedIn ? 'লগইন সম্পন্ন' : 'লগইন করা নেই',
                              style: theme.textTheme.titleMedium?.copyWith(
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                            Text(
                              loggedIn
                                  ? (currentStatus?.userEmail ?? 'Verifier')
                                  : 'Firestore-এ আপলোড করতে লগইন করুন',
                              style: theme.textTheme.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                          ],
                        ),
                      ),
                      if (loggedIn)
                        OutlinedButton(
                          onPressed: onLogout,
                          child: const Text('লগআউট'),
                        )
                      else
                        FilledButton(
                          onPressed: onLogin,
                          child: const Text('লগইন করুন'),
                        ),
                    ],
                  ),
                  const Divider(height: 20),
                  Row(
                    children: [
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              'সর্বশেষ সিঙ্ক',
                              style: theme.textTheme.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                            Text(
                              syncStatus.lastSuccessMillis != null
                                  ? formatTimestamp(syncStatus.lastSuccessMillis!)
                                  : 'এখনো সিঙ্ক হয়নি',
                              style: theme.textTheme.bodyMedium?.copyWith(
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                          ],
                        ),
                      ),
                      FilledButton.tonalIcon(
                        onPressed: syncing ? null : onSyncNow,
                        icon: syncing
                            ? const SizedBox(
                                width: 16,
                                height: 16,
                                child: CircularProgressIndicator(strokeWidth: 2),
                              )
                            : const Icon(Icons.cloud_upload),
                        label: const Text('এখনই সিঙ্ক করুন'),
                      ),
                    ],
                  ),
                  if (syncStatus.lastErrorMessage != null) ...[
                    const SizedBox(height: 10),
                    Container(
                      width: double.infinity,
                      padding: const EdgeInsets.all(10),
                      decoration: BoxDecoration(
                        color: scheme.errorContainer,
                        borderRadius: BorderRadius.circular(8),
                      ),
                      child: Row(
                        children: [
                          Icon(
                            syncStatus.lastErrorCode == 'OFFLINE'
                                ? Icons.wifi_off
                                : Icons.warning_amber_rounded,
                            size: 18,
                            color: scheme.onErrorContainer,
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: Text(
                              _friendlyBanglaSyncError(
                                syncStatus.lastErrorCode,
                                syncStatus.lastErrorMessage!,
                              ),
                              style: theme.textTheme.bodySmall?.copyWith(
                                color: scheme.onErrorContainer,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ],
              ),
            ),
          ),
          const SizedBox(height: 12),
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Icon(
                        permsOk && serviceRunning
                            ? Icons.verified_user
                            : Icons.info_outline,
                        color: permsOk && serviceRunning
                            ? Colors.green
                            : scheme.error,
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Text(
                          'সিস্টেম স্ট্যাটাস',
                          style: theme.textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 12),
                  _StatusRow(
                    label: 'অনুমতি',
                    ok: permsOk,
                    okText: 'সব অনুমতি ঠিক আছে',
                    failText: 'অনুমতি বাকি আছে',
                    actionLabel: permsOk ? null : 'ঠিক করুন',
                    onAction: permsOk ? null : onGoToPermissions,
                  ),
                  const SizedBox(height: 8),
                  _StatusRow(
                    label: 'সার্ভিস',
                    ok: serviceRunning,
                    okText: 'Verifier চলছে',
                    failText: 'সার্ভিস বন্ধ',
                    actionLabel: serviceRunning ? null : 'চালু করুন',
                    onAction: serviceRunning ? null : onStartService,
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 12),
          Card(
            color: scheme.primaryContainer,
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      'আজকের পেমেন্ট: ${snapshot.todayCount}',
                      style: theme.textTheme.titleLarge?.copyWith(
                        color: scheme.onPrimaryContainer,
                        fontWeight: FontWeight.bold,
                      ),
                    ),
                  ),
                  FilledButton.tonalIcon(
                    onPressed: backfilling ? null : onBackfill,
                    icon: backfilling
                        ? const SizedBox(
                            width: 16,
                            height: 16,
                            child: CircularProgressIndicator(strokeWidth: 2),
                          )
                        : const Icon(Icons.sync),
                    label: const Text('৪৮ ঘণ্টা সিঙ্ক'),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 16),
          Row(
            children: [
              Text(
                'সর্বশেষ পেমেন্ট (সর্বোচ্চ ৫০টি)',
                style: theme.textTheme.titleMedium?.copyWith(
                  fontWeight: FontWeight.w600,
                ),
              ),
              const Spacer(),
              if (loading)
                const SizedBox(
                  width: 16,
                  height: 16,
                  child: CircularProgressIndicator(strokeWidth: 2),
                ),
            ],
          ),
          const SizedBox(height: 8),
          if (snapshot.payments.isEmpty)
            Card(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: Column(
                  children: [
                    Icon(
                      Icons.inbox_outlined,
                      size: 40,
                      color: scheme.onSurfaceVariant,
                    ),
                    const SizedBox(height: 8),
                    const Text(
                      'এখনো কোনো পেমেন্ট SMS পাওয়া যায়নি।',
                      textAlign: TextAlign.center,
                    ),
                  ],
                ),
              ),
            )
          else
            ...snapshot.payments.map(
              (item) => _PaymentCard(
                item: item,
                isFailed: syncStatus.failedTrxIds
                    .contains(item.trxId.toUpperCase()),
              ),
            ),
        ],
      ),
    );
  }
}

class _StatusRow extends StatelessWidget {
  const _StatusRow({
    required this.label,
    required this.ok,
    required this.okText,
    required this.failText,
    this.actionLabel,
    this.onAction,
  });

  final String label;
  final bool ok;
  final String okText;
  final String failText;
  final String? actionLabel;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) {
    final color = ok ? Colors.green.shade700 : Colors.red.shade700;
    return Row(
      children: [
        Icon(
          ok ? Icons.check_circle : Icons.cancel,
          size: 18,
          color: color,
        ),
        const SizedBox(width: 8),
        Expanded(
          child: Text('$label: ${ok ? okText : failText}'),
        ),
        if (actionLabel != null && onAction != null)
          TextButton(
            onPressed: onAction,
            child: Text(actionLabel!),
          ),
      ],
    );
  }
}

class _PaymentCard extends StatelessWidget {
  const _PaymentCard({required this.item, this.isFailed = false});

  final PaymentItem item;
  final bool isFailed;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final numberText =
        (item.senderNumber == null || item.senderNumber!.trim().isEmpty)
            ? '—'
            : item.senderNumber!;

    return Card(
      margin: const EdgeInsets.only(bottom: 8),
      child: InkWell(
        borderRadius: BorderRadius.circular(12),
        onTap: () async {
          await Clipboard.setData(ClipboardData(text: item.trxId));
          if (!context.mounted) return;
          ScaffoldMessenger.of(context).showSnackBar(
            SnackBar(
              content: Text('TrxID কপি হয়েছে: ${item.trxId}'),
              duration: const Duration(seconds: 2),
            ),
          );
        },
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  ProviderChip(provider: item.provider),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      formatAmountTk(item.amountTk),
                      style: theme.textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.bold,
                      ),
                    ),
                  ),
                  Text(
                    formatTimestamp(item.effectiveTimeMillis),
                    style: theme.textTheme.bodySmall?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(
                    child: Row(
                      children: [
                        Text(
                          'TrxID: ',
                          style: theme.textTheme.bodySmall,
                        ),
                        Flexible(
                          child: Text(
                            item.trxId,
                            overflow: TextOverflow.ellipsis,
                            style: theme.textTheme.bodyMedium?.copyWith(
                              fontFamily: 'monospace',
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ),
                        const SizedBox(width: 4),
                        Icon(
                          Icons.copy,
                          size: 14,
                          color: theme.colorScheme.onSurfaceVariant,
                        ),
                      ],
                    ),
                  ),
                  Text(
                    numberText,
                    style: theme.textTheme.bodyMedium?.copyWith(
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(width: 8),
                  SyncBadge(synced: item.synced, isFailed: isFailed),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

String _friendlyBanglaSyncError(String? code, String fallback) {
  return switch (code) {
    'PERMISSION_DENIED' =>
      'অনুমতি নেই (permission-denied): আপনার অ্যাকাউন্টে verifier অনুমতি বা Firestore rules পরীক্ষা করুন।',
    'OFFLINE' =>
      'অফলাইন: ইন্টারনেট বা লোকাল এমুলেটর সংযোগ পাওয়া যাচ্ছে না। সংযোগ ফিরলে আবার চেষ্টা হবে।',
    _ => fallback,
  };
}
