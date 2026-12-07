import 'dart:async';
import 'package:flutter/foundation.dart';
import '../config/api_config.dart';
import '../models/models.dart';
import '../services/api_client.dart';
import '../services/secure_session_storage.dart';
import 'cart_provider.dart';

class AuthProvider extends ChangeNotifier {
  final GestoPagoApiClient api;
  final SessionStorage storage;
  final CartProvider cart;
  final bool enableSessionHeartbeat;

  SessionInfo? _session;
  List<CuentaResponse> _cuentas = const [];
  PendingTxInfo? _pendingTx;
  bool _isInitializing = true;
  String? _sessionAlert;
  Timer? _heartbeatTimer;
  bool _checkingSession = false;

  AuthProvider({
    required this.api,
    required this.storage,
    required this.cart,
    this.enableSessionHeartbeat = false,
  }) {
    api.onUnauthorized = (msg) {
      _handleForcedLogout(msg);
    };
  }

  SessionInfo? get session => _session;
  List<CuentaResponse> get cuentas => _cuentas;
  PendingTxInfo? get pendingTx => _pendingTx;
  bool get isInitializing => _isInitializing;
  bool get isAuthenticated => _session != null && api.token != null;
  String? get sessionAlert => _sessionAlert;

  double get saldoTotal =>
      _cuentas.fold(0.0, (sum, c) => sum + c.saldo);

  CuentaResponse? get cuentaPrincipal {
    if (_cuentas.isEmpty) return null;
    for (final c in _cuentas) {
      if (c.isActiva) return c;
    }
    return _cuentas.first;
  }

  Future<void> initialize() async {
    _isInitializing = true;
    notifyListeners();

    final savedUrl = await storage.readCustomApiUrl();
    if (savedUrl != null && savedUrl.isNotEmpty) {
      ApiConfig.setCustomBaseUrl(savedUrl);
    }

    final savedToken = await storage.readToken();
    final savedSession = await storage.readSession();
    _pendingTx = await storage.readPendingTx();

    if (savedToken == null || savedToken.isEmpty || savedSession == null) {
      await _clearLocalState(null);
      _isInitializing = false;
      notifyListeners();
      return;
    }

    api.setToken(savedToken);
    try {
      await api.sesionActual();
      _session = savedSession;
      await refreshCuentas();
      _startSessionHeartbeat();
    } catch (_) {
      await _clearLocalState('Tu sesión previa ya no es válida en el servidor.');
    } finally {
      _isInitializing = false;
      notifyListeners();
    }
  }

  Future<void> establishSession(AuthResponse authResponse) async {
    if (authResponse.token == null ||
        authResponse.sessionId == null ||
        authResponse.correo == null) {
      throw const ApiException(
        status: 500,
        message: 'La respuesta de autenticación no contiene una sesión válida.',
      );
    }
    final info = SessionInfo(
      correo: authResponse.correo!,
      rol: authResponse.rol ?? 'ROLE_USER',
      plataforma: authResponse.plataforma ?? 'FLUTTER',
      sessionId: authResponse.sessionId!,
      clienteId: authResponse.clienteId,
      numeroCuenta: authResponse.numeroCuenta,
    );

    api.setToken(authResponse.token);
    await storage.writeToken(authResponse.token);
    await storage.writeSession(info);
    _session = info;
    _sessionAlert = null;
    await refreshCuentas();
    _startSessionHeartbeat();
    notifyListeners();
  }

  Future<void> refreshCuentas() async {
    final clienteId = _session?.clienteId;
    if (clienteId == null) {
      _cuentas = const [];
      notifyListeners();
      return;
    }
    try {
      _cuentas = await api.buscarCuentas(clienteId: clienteId);
    } catch (_) {
      // Conservar lista anterior si hay error transitorio
    }
    notifyListeners();
  }

  Future<void> setPendingTx(PendingTxInfo? info) async {
    _pendingTx = info;
    await storage.writePendingTx(info);
    notifyListeners();
  }

  Future<void> updateCustomApiUrl(String? url) async {
    ApiConfig.setCustomBaseUrl(url);
    await storage.writeCustomApiUrl(url);
    notifyListeners();
  }

  Future<void> logout({
    String motivo = 'Cierre de sesion manual desde Flutter',
  }) async {
    try {
      if (api.token != null) {
        await api.logout(motivo: motivo);
      }
    } catch (_) {
      // Limpiar siempre sesión local aunque el servidor ya la haya revocado
    } finally {
      await _clearLocalState(null);
      notifyListeners();
    }
  }

  void clearSessionAlert() {
    if (_sessionAlert == null) return;
    _sessionAlert = null;
    notifyListeners();
  }

  Future<void> checkSessionAlive() async {
    if (!isAuthenticated || _checkingSession) return;
    _checkingSession = true;
    try {
      await api.sesionActual();
    } catch (_) {
      // Si el servidor responde 401 (sesión cerrada en otro dispositivo),
      // GestoPagoApiClient invoca onUnauthorized -> _handleForcedLogout automáticamente.
    } finally {
      _checkingSession = false;
    }
  }

  void _startSessionHeartbeat() {
    _heartbeatTimer?.cancel();
    if (!enableSessionHeartbeat) return;
    _heartbeatTimer = Timer.periodic(
      const Duration(seconds: 4),
      (_) => checkSessionAlive(),
    );
  }

  Future<void> _handleForcedLogout(String message) async {
    await _clearLocalState(message);
    notifyListeners();
  }

  Future<void> _clearLocalState(String? alertMessage) async {
    _heartbeatTimer?.cancel();
    _heartbeatTimer = null;
    api.setToken(null);
    await storage.clearAuthData();
    cart.clearCart();
    _session = null;
    _cuentas = const [];
    _pendingTx = null;
    if (alertMessage != null) {
      _sessionAlert = alertMessage;
    }
  }

  @override
  void dispose() {
    _heartbeatTimer?.cancel();
    _heartbeatTimer = null;
    super.dispose();
  }
}
