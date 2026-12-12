import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import '../services/verifier_channel.dart';

class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key, required this.channel});

  final VerifierChannel channel;

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  final TextEditingController _controller = TextEditingController();
  final TextEditingController _emulatorHostController = TextEditingController();
  List<String> _filters = const <String>[];
  EmulatorConfig? _emulatorConfig;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _loadSettings();
  }

  @override
  void dispose() {
    _controller.dispose();
    _emulatorHostController.dispose();
    super.dispose();
  }

  Future<void> _loadSettings() async {
    setState(() => _loading = true);
    try {
      final loaded = await widget.channel.getSenderFilters();
      final emu = await widget.channel.getEmulatorConfig();
      if (!mounted) return;
      _emulatorHostController.text = emu.host;
      setState(() {
        _filters = loaded;
        _emulatorConfig = emu;
      });
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _saveEmulatorHost() async {
    final res =
        await widget.channel.setEmulatorHost(_emulatorHostController.text);
    _emulatorHostController.text = res.host;
    if (!mounted) return;
    final msg = res.restartRequired
        ? 'এমুলেটর হোস্ট সেভ হয়েছে (${res.host})। পরিবর্তন কার্যকর করতে অ্যাপ রিস্টার্ট করুন।'
        : 'এমুলেটর হোস্ট সেভ হয়েছে: ${res.host}';
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(msg)),
    );
  }

  Future<void> _addFilter() async {
    final text = _controller.text.trim();
    if (text.isEmpty) return;
    final updated = await widget.channel.setSenderFilters([..._filters, text]);
    _controller.clear();
    if (!mounted) return;
    setState(() => _filters = updated);
  }

  Future<void> _removeFilter(String target) async {
    final updatedList = _filters.where((item) => item != target).toList();
    final updated = await widget.channel.setSenderFilters(updatedList);
    if (!mounted) return;
    setState(() => _filters = updated);
  }

  Future<void> _resetFilters() async {
    final reset = await widget.channel.resetSenderFilters();
    if (!mounted) return;
    setState(() => _filters = reset);
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('ডিফল্ট সেন্ডার ফিল্টার ফিরে আনা হয়েছে')),
    );
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text(
          'অনুমোদিত SMS সেন্ডার ফিল্টার',
          style: theme.textTheme.titleMedium?.copyWith(
            fontWeight: FontWeight.w600,
          ),
        ),
        const SizedBox(height: 4),
        Text(
          'শুধুমাত্র এই শব্দগুলোর কোনো একটি সেন্ডার অ্যাড্রেসে থাকলে SMS প্রসেস করা হবে (case-insensitive)। '
          'বাকি সব SMS উপেক্ষা করা হয়।',
          style: theme.textTheme.bodySmall?.copyWith(
            color: theme.colorScheme.onSurfaceVariant,
          ),
        ),
        const SizedBox(height: 12),
        Row(
          children: [
            Expanded(
              child: TextField(
                controller: _controller,
                textInputAction: TextInputAction.done,
                onSubmitted: (_) => _addFilter(),
                decoration: const InputDecoration(
                  labelText: 'নতুন সেন্ডার কীওয়ার্ড (যেমন rocket)',
                  border: OutlineInputBorder(),
                ),
              ),
            ),
            const SizedBox(width: 8),
            FilledButton(
              onPressed: _addFilter,
              child: const Text('যোগ করুন'),
            ),
          ],
        ),
        const SizedBox(height: 16),
        if (_loading)
          const Center(child: CircularProgressIndicator())
        else if (_filters.isEmpty)
          const Text('কোনো সেন্ডার ফিল্টার নেই — সব SMS উপেক্ষা করা হবে।')
        else
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: _filters
                .map(
                  (item) => InputChip(
                    label: Text(item),
                    onDeleted: () => _removeFilter(item),
                  ),
                )
                .toList(),
          ),
        const SizedBox(height: 20),
        Align(
          alignment: Alignment.centerLeft,
          child: OutlinedButton.icon(
            onPressed: _resetFilters,
            icon: const Icon(Icons.restart_alt),
            label: const Text('ডিফল্ট তালিকায় ফিরিয়ে নিন'),
          ),
        ),
        if (kDebugMode && (_emulatorConfig?.useEmulator ?? false)) ...[
          const Divider(height: 36),
          Text(
            'Firebase Emulator সেটিংস (Debug)',
            style: theme.textTheme.titleMedium?.copyWith(
              fontWeight: FontWeight.w600,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            'ফোন USB-তে adb reverse ব্যবহার করলে 127.0.0.1 দিন; '
            'Android Emulator ব্যবহার করলে 10.0.2.2 দিন। (Auth: 9099, Firestore: 8080)',
            style: theme.textTheme.bodySmall?.copyWith(
              color: theme.colorScheme.onSurfaceVariant,
            ),
          ),
          const SizedBox(height: 12),
          Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _emulatorHostController,
                  decoration: const InputDecoration(
                    labelText: 'Emulator Host',
                    hintText: '127.0.0.1 বা 10.0.2.2',
                    border: OutlineInputBorder(),
                  ),
                ),
              ),
              const SizedBox(width: 8),
              FilledButton(
                onPressed: _saveEmulatorHost,
                child: const Text('সেভ'),
              ),
            ],
          ),
        ],
      ],
    );
  }
}
