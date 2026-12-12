import 'package:flutter/material.dart';

String formatAmountTk(double amount) {
  final fixed = amount.toStringAsFixed(2);
  final parts = fixed.split('.');
  final intPart = parts[0];
  final decPart = parts[1];
  final buffer = StringBuffer();
  for (var i = 0; i < intPart.length; i++) {
    final fromRight = intPart.length - i;
    buffer.write(intPart[i]);
    if (fromRight > 1 && fromRight % 3 == 1) {
      buffer.write(',');
    }
  }
  return '৳$buffer.$decPart';
}

String formatTimestamp(int millis) {
  final dt = DateTime.fromMillisecondsSinceEpoch(millis).toLocal();
  String two(int n) => n.toString().padLeft(2, '0');
  return '${two(dt.day)}/${two(dt.month)}/${dt.year} ${two(dt.hour)}:${two(dt.minute)}';
}

class ProviderChip extends StatelessWidget {
  const ProviderChip({super.key, required this.provider});

  final String provider;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final (String label, Color bg, Color fg) = switch (provider.toUpperCase()) {
      'BKASH' => ('bKash', const Color(0xFFE2136E), Colors.white),
      'NAGAD' => ('Nagad', const Color(0xFFF26522), Colors.white),
      _ => ('Unknown', scheme.secondaryContainer, scheme.onSecondaryContainer),
    };

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        label,
        style: TextStyle(
          color: fg,
          fontSize: 12,
          fontWeight: FontWeight.w600,
        ),
      ),
    );
  }
}

class SyncBadge extends StatelessWidget {
  const SyncBadge({
    super.key,
    required this.synced,
    this.isFailed = false,
  });

  final int synced;
  final bool isFailed;

  @override
  Widget build(BuildContext context) {
    final (String label, Color bg, Color fg, IconData icon) = synced == 1
        ? (
            'synced',
            Colors.green.shade100,
            Colors.green.shade900,
            Icons.cloud_done_outlined,
          )
        : isFailed
            ? (
                'failed',
                Colors.red.shade100,
                Colors.red.shade900,
                Icons.cloud_off,
              )
            : (
                'pending',
                Colors.amber.shade100,
                Colors.amber.shade900,
                Icons.cloud_upload_outlined,
              );

    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 12, color: fg),
          const SizedBox(width: 4),
          Text(
            label,
            style: TextStyle(
              color: fg,
              fontSize: 11,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }
}
