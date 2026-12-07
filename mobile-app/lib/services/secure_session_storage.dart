import 'dart:convert';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import '../models/models.dart';

abstract class SessionStorage {
  Future<String?> readToken();
  Future<void> writeToken(String? token);

  Future<SessionInfo?> readSession();
  Future<void> writeSession(SessionInfo? info);

  Future<PendingTxInfo?> readPendingTx();
  Future<void> writePendingTx(PendingTxInfo? tx);

  Future<String?> readThemeMode();
  Future<void> writeThemeMode(String mode);

  Future<String?> readCustomApiUrl();
  Future<void> writeCustomApiUrl(String? url);

  Future<void> clearAuthData();
}

class FlutterSecureSessionStorage implements SessionStorage {
  static const _kToken = 'gp_mobile_jwt';
  static const _kSession = 'gp_mobile_session';
  static const _kPendingTx = 'gp_mobile_pending_tx';
  static const _kTheme = 'gp_mobile_theme';
  static const _kApiUrl = 'gp_mobile_api_url';

  final FlutterSecureStorage _storage = const FlutterSecureStorage(
    aOptions: AndroidOptions(encryptedSharedPreferences: true),
  );

  @override
  Future<String?> readToken() async {
    try {
      return await _storage.read(key: _kToken);
    } catch (_) {
      return null;
    }
  }

  @override
  Future<void> writeToken(String? token) async {
    try {
      if (token == null || token.isEmpty) {
        await _storage.delete(key: _kToken);
      } else {
        await _storage.write(key: _kToken, value: token);
      }
    } catch (_) {}
  }

  @override
  Future<SessionInfo?> readSession() async {
    try {
      final raw = await _storage.read(key: _kSession);
      if (raw == null || raw.isEmpty) return null;
      return SessionInfo.fromJson(jsonDecode(raw) as Map<String, dynamic>);
    } catch (_) {
      return null;
    }
  }

  @override
  Future<void> writeSession(SessionInfo? info) async {
    try {
      if (info == null) {
        await _storage.delete(key: _kSession);
      } else {
        await _storage.write(key: _kSession, value: jsonEncode(info.toJson()));
      }
    } catch (_) {}
  }

  @override
  Future<PendingTxInfo?> readPendingTx() async {
    try {
      final raw = await _storage.read(key: _kPendingTx);
      if (raw == null || raw.isEmpty) return null;
      return PendingTxInfo.fromJson(jsonDecode(raw) as Map<String, dynamic>);
    } catch (_) {
      return null;
    }
  }

  @override
  Future<void> writePendingTx(PendingTxInfo? tx) async {
    try {
      if (tx == null) {
        await _storage.delete(key: _kPendingTx);
      } else {
        await _storage.write(key: _kPendingTx, value: jsonEncode(tx.toJson()));
      }
    } catch (_) {}
  }

  @override
  Future<String?> readThemeMode() async {
    try {
      return await _storage.read(key: _kTheme);
    } catch (_) {
      return null;
    }
  }

  @override
  Future<void> writeThemeMode(String mode) async {
    try {
      await _storage.write(key: _kTheme, value: mode);
    } catch (_) {}
  }

  @override
  Future<String?> readCustomApiUrl() async {
    try {
      return await _storage.read(key: _kApiUrl);
    } catch (_) {
      return null;
    }
  }

  @override
  Future<void> writeCustomApiUrl(String? url) async {
    try {
      if (url == null || url.trim().isEmpty) {
        await _storage.delete(key: _kApiUrl);
      } else {
        await _storage.write(key: _kApiUrl, value: url.trim());
      }
    } catch (_) {}
  }

  @override
  Future<void> clearAuthData() async {
    await writeToken(null);
    await writeSession(null);
    await writePendingTx(null);
  }
}

class MemorySessionStorage implements SessionStorage {
  String? _token;
  SessionInfo? _session;
  PendingTxInfo? _pendingTx;
  String? _theme;
  String? _apiUrl;

  @override
  Future<String?> readToken() async => _token;
  @override
  Future<void> writeToken(String? token) async => _token = token;

  @override
  Future<SessionInfo?> readSession() async => _session;
  @override
  Future<void> writeSession(SessionInfo? info) async => _session = info;

  @override
  Future<PendingTxInfo?> readPendingTx() async => _pendingTx;
  @override
  Future<void> writePendingTx(PendingTxInfo? tx) async => _pendingTx = tx;

  @override
  Future<String?> readThemeMode() async => _theme;
  @override
  Future<void> writeThemeMode(String mode) async => _theme = mode;

  @override
  Future<String?> readCustomApiUrl() async => _apiUrl;
  @override
  Future<void> writeCustomApiUrl(String? url) async => _apiUrl = url;

  @override
  Future<void> clearAuthData() async {
    _token = null;
    _session = null;
    _pendingTx = null;
  }
}
