import 'package:flutter/material.dart';
import '../services/verifier_channel.dart';

class PermissionsScreen extends StatefulWidget {
  const PermissionsScreen({
    super.key,
    required this.channel,
    required this.status,
    required this.onStatusChanged,
  });

  final VerifierChannel channel;
  final VerifierStatus? status;
  final Future<void> Function() onStatusChanged;

  @override
  State<PermissionsScreen> createState() => _PermissionsScreenState();
}

class _PermissionsScreenState extends State<PermissionsScreen>
    with WidgetsBindingObserver {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      widget.onStatusChanged();
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final current = widget.status;
    final smsOk = current?.smsGranted ?? false;
    final notifOk = current?.notificationGranted ?? false;
    final batteryOk = current?.batteryOptimizationExempt ?? false;

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          color: scheme.tertiaryContainer,
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Icon(
                      Icons.warning_amber_rounded,
                      color: scheme.onTertiaryContainer,
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        'Android 13+ সাইডলোড নির্দেশনা',
                        style: theme.textTheme.titleSmall?.copyWith(
                          color: scheme.onTertiaryContainer,
                          fontWeight: FontWeight.bold,
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Text(
                  'Play Store-এর বাইরে থেকে APK ইনস্টল করলে SMS অনুমতি চালু করার আগে '
                  'অবশ্যই: App info -> ⋮ -> Allow restricted settings চালু করতে হবে। '
                  'তারপর নিচের SMS অনুমতি দিন।',
                  style: theme.textTheme.bodyMedium?.copyWith(
                    color: scheme.onTertiaryContainer,
                  ),
                ),
                const SizedBox(height: 10),
                OutlinedButton.icon(
                  onPressed: () => widget.channel.openAppSettings(),
                  icon: const Icon(Icons.settings_applications),
                  label: const Text('App info খুলুন'),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        _ChecklistTile(
          title: 'SMS অনুমতি (RECEIVE_SMS ও READ_SMS)',
          subtitle: 'ইনকামিং পেমেন্ট SMS পড়া এবং ৪৮ ঘণ্টার ইনবক্স সিঙ্কের জন্য জরুরি।',
          granted: smsOk,
          buttonLabel: 'অনুমতি দিন',
          onPressed: () async {
            await widget.channel.requestSmsPermissions();
            await widget.onStatusChanged();
          },
        ),
        const SizedBox(height: 8),
        _ChecklistTile(
          title: 'নোটিফিকেশন অনুমতি',
          subtitle: 'ফোরগ্রাউন্ড সার্ভিস "Verifier চলছে" নোটিফিকেশন দেখানোর জন্য।',
          granted: notifOk,
          buttonLabel: 'অনুমতি দিন',
          onPressed: () async {
            await widget.channel.requestNotificationPermission();
            await widget.onStatusChanged();
          },
        ),
        const SizedBox(height: 8),
        _ChecklistTile(
          title: 'ব্যাটারি অপ্টিমাইজেশন ছাড়',
          subtitle: 'ব্যাকগ্রাউন্ডে অ্যাপ বন্ধ হওয়া রোধ করতে "Unrestricted" বা ছাড় দিন।',
          granted: batteryOk,
          buttonLabel: 'সেটিংস খুলুন',
          onPressed: () async {
            await widget.channel.requestBatteryOptimizationExemption();
            await widget.onStatusChanged();
          },
        ),
      ],
    );
  }
}

class _ChecklistTile extends StatelessWidget {
  const _ChecklistTile({
    required this.title,
    required this.subtitle,
    required this.granted,
    required this.buttonLabel,
    required this.onPressed,
  });

  final String title;
  final String subtitle;
  final bool granted;
  final String buttonLabel;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    final statusColor = granted ? Colors.green.shade700 : Colors.red.shade700;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(
              granted ? Icons.check_circle : Icons.cancel,
              color: statusColor,
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: Theme.of(context).textTheme.titleSmall?.copyWith(
                          fontWeight: FontWeight.w600,
                        ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    subtitle,
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                  const SizedBox(height: 6),
                  Text(
                    granted ? 'সক্রিয় আছে' : 'সক্রিয় নয়',
                    style: TextStyle(
                      color: statusColor,
                      fontWeight: FontWeight.w600,
                      fontSize: 12,
                    ),
                  ),
                ],
              ),
            ),
            if (!granted)
              FilledButton.tonal(
                onPressed: onPressed,
                child: Text(buttonLabel),
              ),
          ],
        ),
      ),
    );
  }
}
