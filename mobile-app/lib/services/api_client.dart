import 'dart:async';
import 'dart:convert';
import 'package:http/http.dart' as http;
import '../config/api_config.dart';
import '../models/models.dart';

class ApiException implements Exception {
  final int status;
  final String message;
  final dynamic data;
  final Map<String, String>? fieldErrors;

  const ApiException({
    required this.status,
    required this.message,
    this.data,
    this.fieldErrors,
  });

  @override
  String toString() => 'ApiException($status): $message';
}

typedef UnauthorizedHandler = void Function(String message);

class GestoPagoApiClient {
  final http.Client _http;
  String? _token;
  UnauthorizedHandler? onUnauthorized;

  GestoPagoApiClient({http.Client? httpClient})
      : _http = httpClient ?? http.Client();

  String? get token => _token;
  void setToken(String? token) {
    _token = (token != null && token.isNotEmpty) ? token : null;
  }

  Future<dynamic> _request(
    String path, {
    String method = 'GET',
    Map<String, dynamic>? body,
    bool auth = true,
    Duration timeout = const Duration(seconds: 25),
  }) async {
    final uri = Uri.parse('${ApiConfig.baseUrl}$path');
    final headers = <String, String>{
      'Accept': 'application/json',
      if (body != null) 'Content-Type': 'application/json; charset=UTF-8',
      if (auth && _token != null) 'Authorization': 'Bearer $_token',
    };

    http.Response response;
    try {
      final encoded = body != null ? jsonEncode(body) : null;
      switch (method) {
        case 'POST':
          response = await _http
              .post(uri, headers: headers, body: encoded)
              .timeout(timeout);
          break;
        case 'PUT':
          response = await _http
              .put(uri, headers: headers, body: encoded)
              .timeout(timeout);
          break;
        case 'PATCH':
          response = await _http
              .patch(uri, headers: headers, body: encoded)
              .timeout(timeout);
          break;
        case 'DELETE':
          response = await _http
              .delete(uri, headers: headers, body: encoded)
              .timeout(timeout);
          break;
        default:
          response = await _http.get(uri, headers: headers).timeout(timeout);
      }
    } on TimeoutException {
      throw const ApiException(
        status: 504,
        message:
            'Tiempo de espera agotado al comunicar con el servidor. Si realizaste un pago, verifica su estatus antes de reintentar.',
      );
    } catch (_) {
      throw ApiException(
        status: 0,
        message:
            'No fue posible conectar con el servidor (${ApiConfig.baseUrl}). Verifica tu red o la URL del backend.',
      );
    }

    Map<String, dynamic>? parsed;
    if (response.bodyBytes.isNotEmpty) {
      try {
        final decoded = jsonDecode(utf8.decode(response.bodyBytes));
        if (decoded is Map<String, dynamic>) {
          parsed = decoded;
        }
      } catch (_) {}
    }

    if (response.statusCode == 401 && auth) {
      final msg = parsed?['message']?.toString() ??
          'Tu sesión expiró o fue cerrada desde otra plataforma.';
      _token = null;
      onUnauthorized?.call(msg);
      throw ApiException(status: 401, message: msg, data: parsed?['data']);
    }

    if (response.statusCode < 200 || response.statusCode >= 300) {
      Map<String, String>? fieldErrors;
      final rawErrors = parsed?['errors'];
      if (rawErrors is Map) {
        fieldErrors = rawErrors.map(
          (k, v) => MapEntry(k.toString(), v.toString()),
        );
      }
      throw ApiException(
        status: response.statusCode,
        message: parsed?['message']?.toString() ??
            'Error inesperado del servidor (HTTP ${response.statusCode}).',
        data: parsed?['data'],
        fieldErrors: fieldErrors,
      );
    }

    if (parsed != null && parsed['success'] == false) {
      throw ApiException(
        status: response.statusCode,
        message: parsed['message']?.toString() ?? 'La operación no pudo completarse.',
        data: parsed['data'],
      );
    }

    return parsed != null ? parsed['data'] : null;
  }

  // ==================== AUTH & 2FA ====================

  Future<AuthResponse> login({
    required String correo,
    required String password,
    String metodo2fa = 'EMAIL_OTP',
    bool forzarCierreSesionPrevia = false,
    String dispositivo = 'GestoPago Flutter Mobile',
  }) async {
    final data = await _request(
      '/auth/login',
      method: 'POST',
      auth: false,
      body: {
        'correo': correo.trim().toLowerCase(),
        'password': password,
        'plataforma': 'FLUTTER',
        'dispositivo': dispositivo,
        'metodo2fa': metodo2fa,
        'forzarCierreSesionPrevia': forzarCierreSesionPrevia,
      },
    );
    return AuthResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<AuthResponse> verificar2FA({
    required String desafio2FAId,
    required String codigo,
    bool forzarCierreSesionPrevia = false,
  }) async {
    final data = await _request(
      '/auth/2fa/verificar',
      method: 'POST',
      auth: false,
      body: {
        'desafioId': desafio2FAId,
        'codigoOtp': codigo.trim(),
        'forzarCierreSesionPrevia': forzarCierreSesionPrevia,
      },
    );
    return AuthResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<AuthResponse> recuperar2FA({
    required String correo,
    required String password,
    required String codigoRecuperacion,
    bool forzarCierreSesionPrevia = false,
  }) async {
    final data = await _request(
      '/auth/2fa/recuperar',
      method: 'POST',
      auth: false,
      body: {
        'correo': correo.trim().toLowerCase(),
        'password': password,
        'codigoRecuperacion': codigoRecuperacion.trim(),
        'plataforma': 'FLUTTER',
        'dispositivo': 'GestoPago Flutter Mobile (Recuperacion)',
        'forzarCierreSesionPrevia': forzarCierreSesionPrevia,
      },
    );
    return AuthResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<SesionActivaResponse> sesionActual() async {
    final data = await _request('/auth/sesion-actual', method: 'POST');
    return SesionActivaResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<TotpSetupResponse> configurarTotp() async {
    final data = await _request('/auth/2fa/configurar-totp', method: 'POST');
    return TotpSetupResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<void> confirmarTotp(String codigo) async {
    await _request(
      '/auth/2fa/confirmar-totp',
      method: 'POST',
      body: {'codigoOtp': codigo.trim()},
    );
  }

  Future<void> logout({String motivo = 'Cierre de sesion manual desde Flutter'}) async {
    await _request(
      '/auth/logout',
      method: 'POST',
      body: {'motivo': motivo},
    );
  }

  // ==================== CATALOGO ====================

  Future<CatalogoPaginadoResponse> catalogo({
    String? categoria,
    String? busqueda,
    int page = 0,
    int size = 12,
    bool soloDisponibles = true,
  }) async {
    final data = await _request(
      '/productos/catalogo',
      method: 'POST',
      timeout: const Duration(seconds: 25),
      body: {
        if (categoria != null && categoria.isNotEmpty) 'categoria': categoria,
        if (busqueda != null && busqueda.trim().isNotEmpty)
          'busqueda': busqueda.trim(),
        'page': page,
        'size': size,
        'soloDisponibles': soloDisponibles,
      },
    );
    return CatalogoPaginadoResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<CatProduct> detalleProducto({
    required String idProducto,
    String? idServicio,
  }) async {
    final data = await _request(
      '/productos/detalle',
      method: 'POST',
      body: {
        'idProducto': idProducto,
        if (idServicio != null && idServicio.isNotEmpty) 'idServicio': idServicio,
      },
    );
    return CatProduct.fromJson(data as Map<String, dynamic>);
  }

  // ==================== CUENTAS ====================

  Future<List<CuentaResponse>> buscarCuentas({int? clienteId}) async {
    final data = await _request(
      '/cuentas/buscar',
      method: 'POST',
      body: {'clienteId': ?clienteId},
    );
    final list = data as List? ?? const [];
    return list
        .whereType<Map<String, dynamic>>()
        .map(CuentaResponse.fromJson)
        .toList();
  }

  Future<CuentaResponse> actualizarEstatusCuenta({
    required String numeroCuenta,
    required String estatus,
  }) async {
    final data = await _request(
      '/cuentas/estatus',
      method: 'PATCH',
      body: {'numeroCuenta': numeroCuenta, 'estatus': estatus},
    );
    return CuentaResponse.fromJson(data as Map<String, dynamic>);
  }

  // ==================== TRANSACCIONES ====================

  Future<TransaccionResponse> pagar({
    required String claveIdempotencia,
    required String numeroCuenta,
    required String idServicio,
    required String idProducto,
    required double monto,
    required String referencia,
  }) async {
    final data = await _request(
      '/transacciones/pagar',
      method: 'POST',
      timeout: const Duration(seconds: 35),
      body: {
        'claveIdempotencia': claveIdempotencia,
        'numeroCuenta': numeroCuenta,
        'idServicio': idServicio,
        'idProducto': idProducto,
        'monto': double.parse(monto.toStringAsFixed(2)),
        'referencia': referencia.trim(),
      },
    );
    return TransaccionResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<TransaccionResponse> consultarTransaccion({
    String? folio,
    String? claveIdempotencia,
  }) async {
    final data = await _request(
      '/transacciones/consultar',
      method: 'POST',
      body: {
        if (folio != null && folio.isNotEmpty) 'folio': folio,
        if (claveIdempotencia != null && claveIdempotencia.isNotEmpty)
          'claveIdempotencia': claveIdempotencia,
      },
    );
    return TransaccionResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<HistorialPaginadoResponse> historial({
    String? busqueda,
    int page = 0,
    int size = 10,
  }) async {
    final data = await _request(
      '/transacciones/historial',
      method: 'POST',
      body: {
        if (busqueda != null && busqueda.trim().isNotEmpty)
          'busqueda': busqueda.trim(),
        'page': page,
        'size': size,
      },
    );
    return HistorialPaginadoResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<TransaccionResponse> conciliar({
    required String folio,
    required String resultadoConfirmado,
    String? numAutorizacion,
    required String motivo,
  }) async {
    final data = await _request(
      '/transacciones/conciliar',
      method: 'POST',
      body: {
        'folio': folio.trim(),
        'resultadoConfirmado': resultadoConfirmado,
        if (numAutorizacion != null && numAutorizacion.trim().isNotEmpty)
          'numAutorizacion': numAutorizacion.trim(),
        'motivo': motivo.trim(),
      },
    );
    return TransaccionResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<TransaccionResponse> reenviarTicket({
    String? folio,
    String? claveIdempotencia,
  }) async {
    final data = await _request(
      '/transacciones/ticket/reenviar',
      method: 'POST',
      body: {
        if (folio != null && folio.isNotEmpty) 'folio': folio,
        if (claveIdempotencia != null && claveIdempotencia.isNotEmpty)
          'claveIdempotencia': claveIdempotencia,
      },
    );
    return TransaccionResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<bool> probarConexion(String baseUrl) async {
    var clean = baseUrl.trim();
    while (clean.endsWith('/')) {
      clean = clean.substring(0, clean.length - 1);
    }
    if (clean.isEmpty) {
      return false;
    }
    try {
      final resp = await _http
          .get(Uri.parse('$clean/actuator/health'))
          .timeout(const Duration(seconds: 5));
      return resp.statusCode >= 200 && resp.statusCode < 300;
    } catch (_) {
      return false;
    }
  }

  // ==================== CLIENTES & USUARIOS ====================

  Future<ClienteResponse> registrarCliente(Map<String, dynamic> payload) async {
    final data = await _request(
      '/clientes',
      method: 'POST',
      auth: false,
      body: payload,
    );
    return ClienteResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<List<ClienteResponse>> buscarClientes() async {
    final data = await _request('/clientes/buscar', method: 'POST', body: {});
    final list = data as List? ?? const [];
    return list
        .whereType<Map<String, dynamic>>()
        .map(ClienteResponse.fromJson)
        .toList();
  }

  Future<UsuarioResponse> consultarPerfil() async {
    final data = await _request('/usuarios/perfil');
    return UsuarioResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<UsuarioResponse> actualizarUsuario({
    required String correo,
    String? password,
  }) async {
    final data = await _request(
      '/usuarios',
      method: 'PUT',
      body: {
        'correo': correo,
        if (password != null && password.isNotEmpty) 'password': password,
      },
    );
    return UsuarioResponse.fromJson(data as Map<String, dynamic>);
  }

  Future<List<UsuarioResponse>> buscarUsuarios() async {
    final data = await _request('/usuarios/buscar', method: 'POST', body: {});
    final list = data as List? ?? const [];
    return list
        .whereType<Map<String, dynamic>>()
        .map(UsuarioResponse.fromJson)
        .toList();
  }

  Future<UsuarioResponse> cambiarEstatusUsuario({
    required String correo,
    required bool activo,
  }) async {
    final data = await _request(
      '/usuarios/estatus',
      method: 'PATCH',
      body: {'correo': correo, 'activo': activo},
    );
    return UsuarioResponse.fromJson(data as Map<String, dynamic>);
  }
}
