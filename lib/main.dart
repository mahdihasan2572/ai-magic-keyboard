import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  runApp(const AiMagicKeyboardApp());
}

class AiMagicKeyboardApp extends StatelessWidget {
  const AiMagicKeyboardApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Ai Magic Keyboard',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        colorSchemeSeed: const Color(0xFF0A241E),
        useMaterial3: true,
      ),
      home: const HomeScreen(),
    );
  }
}

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  final TextEditingController _controller = TextEditingController();
  List<String> _keys = [];
  int _activeIndex = 0;

  @override
  void initState() {
    super.initState();
    _loadKeys();
  }

  Future<void> _loadKeys() async {
    final prefs = await SharedPreferences.getInstance();
    final raw = prefs.getString('gemini_api_keys');
    final idx = prefs.getInt('active_key_index') ?? 0;
    if (raw != null) {
      final list = List<String>.from(jsonDecode(raw));
      setState(() {
        _keys = list;
        _activeIndex = list.isEmpty ? 0 : idx.clamp(0, list.length - 1);
      });
    }
  }

  Future<void> _saveKey() async {
    final key = _controller.text.trim();
    if (key.isEmpty) return;
    final prefs = await SharedPreferences.getInstance();
    setState(() {
      _keys.add(key);
      _activeIndex = _keys.length - 1;
      _controller.clear();
    });
    await prefs.setString('gemini_api_keys', jsonEncode(_keys));
    await prefs.setInt('active_key_index', _activeIndex);
    if (mounted) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('API Key সেভ হয়েছে।')),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Ai Magic Keyboard')),
      body: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Card(
              child: Padding(
                padding: EdgeInsets.all(14),
                child: Text(
                  '১. নিচে Gemini API Key সেভ করুন।\n'
                  '২. ফোনের Settings -> Keyboard -> Manage keyboards থেকে Ai Magic Keyboard চালু করুন।\n'
                  '৩. WhatsApp, Facebook বা YouTube-এ গিয়ে কিবোর্ড বদলে এটি বেছে নিন।',
                ),
              ),
            ),
            const SizedBox(height: 16),
            TextField(
              controller: _controller,
              decoration: const InputDecoration(
                labelText: 'Gemini API Key',
                border: OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 10),
            FilledButton(
              onPressed: _saveKey,
              child: const Text('API Key সেভ ও সক্রিয় করুন'),
            ),
            const SizedBox(height: 14),
            Text('সংরক্ষিত Key: ${_keys.length} টি | সক্রিয়: ${_keys.isEmpty ? "নেই" : "#${_activeIndex + 1}"}'),
          ],
        ),
      ),
    );
  }
}
