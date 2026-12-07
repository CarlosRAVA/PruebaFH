import 'package:flutter/material.dart';
import '../services/secure_session_storage.dart';

class ThemeProvider extends ChangeNotifier {
  final SessionStorage _storage;
  ThemeMode _mode = ThemeMode.light;

  ThemeProvider(this._storage);

  ThemeMode get mode => _mode;
  bool get isDark => _mode == ThemeMode.dark;

  Future<void> load() async {
    final saved = await _storage.readThemeMode();
    if (saved == 'dark') {
      _mode = ThemeMode.dark;
      notifyListeners();
    }
  }

  Future<void> toggle() async {
    _mode = isDark ? ThemeMode.light : ThemeMode.dark;
    notifyListeners();
    await _storage.writeThemeMode(isDark ? 'dark' : 'light');
  }
}
