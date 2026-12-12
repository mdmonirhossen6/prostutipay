import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import '../services/verifier_channel.dart';
import '../widgets/payment_widgets.dart';

class TestParserScreen extends StatefulWidget {
  const TestParserScreen({super.key, required this.channel});

  final VerifierChannel channel;

  @override
  State<TestParserScreen> createState() => _TestParserScreenState();
}

class _TestParserScreenState extends State<TestParserScreen> {
  final TextEditingController _senderController = TextEditingController();
  final TextEditingController _bodyController = TextEditingController();
  final TextEditingController _fakeTrxController = TextEditingController();
  final TextEditingController _fakeAmountController =
      TextEditingController(text: '150');
  final TextEditingController _fakeNumberController =
      TextEditingController(text: '01700000000');

  String _fakeProvider = 'BKASH';
  bool _insertingFake = false;
  bool _hasTested = false;
  bool _testing = false;
  ParsedPreview? _result;

  static const String _bkashSample =
      'You have received Tk 139.00 from 01608920854. Fee Tk 0.00. '
      'Balance Tk 714.05. TrxID DL57F0G03D at 05/12/2026 13:19';

  static const String _nagadSample = 'Money Received.\n'
      'Amount: Tk 160.00\n'
      'Sender: 01572927339\n'
      'Ref: N/A\n'
      'TxnID: 76ANLT5M\n'
      'Balance: Tk 1546.08\n'
      '10/11/2026 22:21';

  @override
  void dispose() {
    _senderController.dispose();
    _bodyController.dispose();
    _fakeTrxController.dispose();
    _fakeAmountController.dispose();
    _fakeNumberController.dispose();
    super.dispose();
  }

  Future<void> _insertFakePayment() async {
    if (!kDebugMode) return;
    final trxId = _fakeTrxController.text.trim().isEmpty
        ? 'TEST${DateTime.now().millisecondsSinceEpoch % 1000000}'
        : _fakeTrxController.text.trim().toUpperCase();
    final amount = double.tryParse(_fakeAmountController.text.trim()) ?? 0.0;
    if (amount <= 0.0) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('সঠিক পরিমাণ (টাকা) দিন।')),
      );
      return;
    }

    setState(() => _insertingFake = true);
    try {
      final res = await widget.channel.insertFakePayment(
        trxId: trxId,
        amountTk: amount,
        provider: _fakeProvider,
        senderNumber: _fakeNumberController.text.trim().isEmpty
            ? null
            : _fakeNumberController.text.trim(),
      );
      if (!mounted) return;
      final msg = res.inserted
          ? 'ফেক পেমেন্ট যোগ হয়েছে (${res.trxId}) এবং সিঙ্ক শুরু হয়েছে।'
          : (res.message ?? 'TrxID ইতিমধ্যেই আছে (${res.trxId})।');
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
    } finally {
      if (mounted) setState(() => _insertingFake = false);
    }
  }

  Future<void> _runParse() async {
    setState(() => _testing = true);
    try {
      final parsed = await widget.channel.testParse(
        senderAddress: _senderController.text.trim(),
        body: _bodyController.text,
      );
      if (!mounted) return;
      setState(() {
        _result = parsed;
        _hasTested = true;
      });
    } finally {
      if (mounted) setState(() => _testing = false);
    }
  }

  void _fillSample(String sender, String body) {
    _senderController.text = sender;
    _bodyController.text = body;
    _runParse();
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text(
          'অফলাইন পার্সার টেস্ট',
          style: theme.textTheme.titleMedium?.copyWith(
            fontWeight: FontWeight.w600,
          ),
        ),
        const SizedBox(height: 4),
        Text(
          'যেকোনো SMS টেক্সট পেস্ট করে দেখুন সঠিকভাবে পার্স হয় কি না।',
          style: theme.textTheme.bodySmall?.copyWith(
            color: scheme.onSurfaceVariant,
          ),
        ),
        const SizedBox(height: 12),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            OutlinedButton(
              onPressed: () => _fillSample('bKash', _bkashSample),
              child: const Text('bKash নমুনা'),
            ),
            OutlinedButton(
              onPressed: () => _fillSample('NAGAD', _nagadSample),
              child: const Text('Nagad নমুনা'),
            ),
            TextButton(
              onPressed: () {
                _senderController.clear();
                _bodyController.clear();
                setState(() {
                  _hasTested = false;
                  _result = null;
                });
              },
              child: const Text('মুছুন'),
            ),
          ],
        ),
        const SizedBox(height: 12),
        TextField(
          controller: _senderController,
          decoration: const InputDecoration(
            labelText: 'সেন্ডার অ্যাড্রেস (ঐচ্ছিক, যেমন bKash বা NAGAD)',
            border: OutlineInputBorder(),
          ),
        ),
        const SizedBox(height: 12),
        TextField(
          controller: _bodyController,
          minLines: 4,
          maxLines: 8,
          decoration: const InputDecoration(
            labelText: 'SMS টেক্সট এখানে পেস্ট করুন',
            border: OutlineInputBorder(),
            alignLabelWithHint: true,
          ),
        ),
        const SizedBox(height: 12),
        FilledButton.icon(
          onPressed: _testing ? null : _runParse,
          icon: const Icon(Icons.play_arrow),
          label: const Text('পার্স করুন'),
        ),
        const SizedBox(height: 16),
        if (_hasTested)
          if (_result == null)
            Card(
              color: scheme.errorContainer,
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Row(
                  children: [
                    Icon(Icons.error_outline, color: scheme.onErrorContainer),
                    const SizedBox(width: 10),
                    Text(
                      'পার্স হয়নি',
                      style: theme.textTheme.titleMedium?.copyWith(
                        color: scheme.onErrorContainer,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
            )
          else
            Card(
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        ProviderChip(provider: _result!.provider),
                        const Spacer(),
                        Text(
                          formatAmountTk(_result!.amountTk),
                          style: theme.textTheme.titleLarge?.copyWith(
                            fontWeight: FontWeight.bold,
                          ),
                        ),
                      ],
                    ),
                    const Divider(height: 20),
                    _KvRow(label: 'TrxID', value: _result!.trxId, mono: true),
                    const SizedBox(height: 6),
                    _KvRow(
                      label: 'প্রেরক নম্বর',
                      value: _result!.senderNumber ?? '—',
                    ),
                    const SizedBox(height: 6),
                    _KvRow(
                      label: 'SMS সময়',
                      value: _result!.smsTimeMillis != null
                          ? formatTimestamp(_result!.smsTimeMillis!)
                          : '—',
                    ),
                  ],
                ),
              ),
            ),
        if (kDebugMode) ...[
          const Divider(height: 36),
          Text(
            'ডামি পেমেন্ট টেস্ট (Debug Only)',
            style: theme.textTheme.titleMedium?.copyWith(
              fontWeight: FontWeight.w600,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            'আসল SMS ছাড়াই লোকাল DB-তে পেমেন্ট যোগ করে Firestore সিঙ্ক টেস্ট করুন।',
            style: theme.textTheme.bodySmall?.copyWith(
              color: scheme.onSurfaceVariant,
            ),
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _fakeTrxController,
            decoration: const InputDecoration(
              labelText: 'TrxID (খালি রাখলে অটো তৈরি হবে)',
              border: OutlineInputBorder(),
            ),
          ),
          const SizedBox(height: 10),
          Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _fakeAmountController,
                  keyboardType:
                      const TextInputType.numberWithOptions(decimal: true),
                  decoration: const InputDecoration(
                    labelText: 'Amount (Tk)',
                    border: OutlineInputBorder(),
                  ),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: DropdownButtonFormField<String>(
                  initialValue: _fakeProvider,
                  decoration: const InputDecoration(
                    labelText: 'Provider',
                    border: OutlineInputBorder(),
                  ),
                  items: const [
                    DropdownMenuItem(value: 'BKASH', child: Text('BKASH')),
                    DropdownMenuItem(value: 'NAGAD', child: Text('NAGAD')),
                    DropdownMenuItem(value: 'UNKNOWN', child: Text('UNKNOWN')),
                  ],
                  onChanged: (value) {
                    if (value != null) setState(() => _fakeProvider = value);
                  },
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),
          TextField(
            controller: _fakeNumberController,
            decoration: const InputDecoration(
              labelText: 'প্রেরক নম্বর (ঐচ্ছিক)',
              border: OutlineInputBorder(),
            ),
          ),
          const SizedBox(height: 12),
          FilledButton.tonalIcon(
            onPressed: _insertingFake ? null : _insertFakePayment,
            icon: _insertingFake
                ? const SizedBox(
                    width: 16,
                    height: 16,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : const Icon(Icons.add_circle_outline),
            label: const Text('Insert fake payment'),
          ),
        ],
      ],
    );
  }
}

class _KvRow extends StatelessWidget {
  const _KvRow({
    required this.label,
    required this.value,
    this.mono = false,
  });

  final String label;
  final String value;
  final bool mono;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Text('$label: '),
        Expanded(
          child: Text(
            value,
            textAlign: TextAlign.end,
            style: TextStyle(
              fontWeight: FontWeight.w600,
              fontFamily: mono ? 'monospace' : null,
            ),
          ),
        ),
      ],
    );
  }
}
