double _toDouble(dynamic value) {
  if (value == null) return 0.0;
  if (value is num) return value.toDouble();
  return double.tryParse(value.toString()) ?? 0.0;
}

int _toInt(dynamic value) {
  if (value == null) return 0;
  if (value is num) return value.toInt();
  return int.tryParse(value.toString()) ?? 0;
}

String _toString(dynamic value, [String fallback = '']) {
  if (value == null) return fallback;
  return value.toString();
}

List<String> _toStringList(dynamic value) {
  if (value is List) {
    return value.map((e) => e.toString()).toList();
  }
  return const [];
}

class AuthResponse {
  final String? token;
  final String? correo;
  final String? rol;
  final String? plataforma;
  final String? sessionId;
  final bool requiere2FA;
  final String? desafio2FAId;
  final String? metodo2FA;
  final String? codigoOtpDemo;
  final bool requiereConfiguracionTotp;
  final String? secretoTotpManual;
  final String? otpauthUri;
  final List<String> codigosRecuperacion;
  final String? mensaje;
  final int? clienteId;
  final String? numeroCuenta;

  const AuthResponse({
    this.token,
    this.correo,
    this.rol,
    this.plataforma,
    this.sessionId,
    required this.requiere2FA,
    this.desafio2FAId,
    this.metodo2FA,
    this.codigoOtpDemo,
    this.requiereConfiguracionTotp = false,
    this.secretoTotpManual,
    this.otpauthUri,
    this.codigosRecuperacion = const [],
    this.mensaje,
    this.clienteId,
    this.numeroCuenta,
  });

  factory AuthResponse.fromJson(Map<String, dynamic> json) {
    return AuthResponse(
      token: json['token']?.toString(),
      correo: json['correo']?.toString(),
      rol: json['rol']?.toString(),
      plataforma: json['plataforma']?.toString(),
      sessionId: json['sessionId']?.toString(),
      requiere2FA: json['requiere2fa'] == true || json['requiere2FA'] == true,
      desafio2FAId: (json['desafioId'] ?? json['desafio2FAId'])?.toString(),
      metodo2FA: (json['metodo2fa'] ?? json['metodo2FA'])?.toString(),
      codigoOtpDemo: json['codigoOtpDemo']?.toString(),
      requiereConfiguracionTotp: json['requiereConfigurarTotp'] == true ||
          json['requiereConfiguracionTotp'] == true,
      secretoTotpManual:
          (json['totpSecret'] ?? json['secretoTotpManual'])?.toString(),
      otpauthUri: (json['otpAuthUrl'] ?? json['otpauthUri'])?.toString(),
      codigosRecuperacion: _toStringList(
        json['codigosRecuperacionGenerados'] ?? json['codigosRecuperacion'],
      ),
      mensaje: json['mensaje']?.toString(),
      clienteId: json['clienteId'] != null ? _toInt(json['clienteId']) : null,
      numeroCuenta: json['numeroCuenta']?.toString(),
    );
  }
}

class SessionInfo {
  final String correo;
  final String rol;
  final String plataforma;
  final String sessionId;
  final int? clienteId;
  final String? numeroCuenta;

  const SessionInfo({
    required this.correo,
    required this.rol,
    required this.plataforma,
    required this.sessionId,
    this.clienteId,
    this.numeroCuenta,
  });

  bool get isAdmin => rol.toUpperCase() == 'ROLE_ADMIN';

  Map<String, dynamic> toJson() => {
        'correo': correo,
        'rol': rol,
        'plataforma': plataforma,
        'sessionId': sessionId,
        'clienteId': clienteId,
        'numeroCuenta': numeroCuenta,
      };

  factory SessionInfo.fromJson(Map<String, dynamic> json) {
    return SessionInfo(
      correo: _toString(json['correo']),
      rol: _toString(json['rol'], 'ROLE_USER'),
      plataforma: _toString(json['plataforma'], 'FLUTTER'),
      sessionId: _toString(json['sessionId']),
      clienteId: json['clienteId'] != null ? _toInt(json['clienteId']) : null,
      numeroCuenta: json['numeroCuenta']?.toString(),
    );
  }
}

class SesionActivaResponse {
  final String sessionId;
  final String correo;
  final String rol;
  final String plataforma;
  final String? dispositivo;
  final bool activa;
  final String fechaInicio;
  final String fechaExpiracion;

  const SesionActivaResponse({
    required this.sessionId,
    required this.correo,
    required this.rol,
    required this.plataforma,
    this.dispositivo,
    required this.activa,
    required this.fechaInicio,
    required this.fechaExpiracion,
  });

  factory SesionActivaResponse.fromJson(Map<String, dynamic> json) {
    return SesionActivaResponse(
      sessionId: _toString(json['sessionId']),
      correo: _toString(json['correo']),
      rol: _toString(json['rol']),
      plataforma: _toString(json['plataforma']),
      dispositivo: json['dispositivo']?.toString(),
      activa: json['activa'] == true,
      fechaInicio: _toString(json['fechaInicio']),
      fechaExpiracion: _toString(json['fechaExpiracion']),
    );
  }
}

class TotpSetupResponse {
  final String correo;
  final bool totpConfigurado;
  final String secretoManual;
  final String otpauthUri;
  final String issuer;
  final List<String> codigosRecuperacion;
  final String mensaje;

  const TotpSetupResponse({
    required this.correo,
    required this.totpConfigurado,
    required this.secretoManual,
    required this.otpauthUri,
    required this.issuer,
    required this.codigosRecuperacion,
    required this.mensaje,
  });

  factory TotpSetupResponse.fromJson(Map<String, dynamic> json) {
    return TotpSetupResponse(
      correo: _toString(json['correo']),
      totpConfigurado: json['totpConfigurado'] == true,
      secretoManual: _toString(json['totpSecret'] ?? json['secretoManual']),
      otpauthUri: _toString(json['otpAuthUrl'] ?? json['otpauthUri']),
      issuer: _toString(json['issuer'], 'GestoPago'),
      codigosRecuperacion: _toStringList(json['codigosRecuperacion']),
      mensaje: _toString(
        json['mensaje'],
        'Configuración de Google Authenticator generada exitosamente.',
      ),
    );
  }
}

class CatProduct {
  final String id;
  final String name;
  final String status;
  final String idServicio;
  final String servicio;
  final String idProducto;
  final String nombreProducto;
  final String descripcion;
  final double precio;
  final String categoria;
  final String? tipoFront;
  final String? tipoReferencia;
  final String? leyenda;
  final String? imagenUrl;
  final bool disponible;

  const CatProduct({
    required this.id,
    required this.name,
    required this.status,
    required this.idServicio,
    required this.servicio,
    required this.idProducto,
    required this.nombreProducto,
    required this.descripcion,
    required this.precio,
    required this.categoria,
    this.tipoFront,
    this.tipoReferencia,
    this.leyenda,
    this.imagenUrl,
    required this.disponible,
  });

  String get key => idProducto.isNotEmpty ? idProducto : id;
  String get displayName => nombreProducto.isNotEmpty ? nombreProducto : name;
  bool get isVariableAmount => tipoFront == '2' || precio <= 0;

  factory CatProduct.fromJson(Map<String, dynamic> json) {
    final id = _toString(json['id']);
    final idProducto = _toString(json['idProducto'], id);
    final name = _toString(json['name']);
    final nombreProducto = _toString(json['nombreProducto'], name);
    return CatProduct(
      id: id,
      name: name,
      status: _toString(json['status'], 'ACTIVE'),
      idServicio: _toString(json['idServicio']),
      servicio: _toString(json['servicio']),
      idProducto: idProducto,
      nombreProducto: nombreProducto,
      descripcion: _toString(json['descripcion']),
      precio: _toDouble(json['precio']),
      categoria: _toString(json['categoria'], 'Servicios'),
      tipoFront: json['tipoFront']?.toString(),
      tipoReferencia: json['tipoReferencia']?.toString(),
      leyenda: (json['leyenda'] ?? json['descripcion'])?.toString(),
      imagenUrl: json['imagenUrl']?.toString(),
      disponible: json['disponible'] != false,
    );
  }
}

class CatalogoPaginadoResponse {
  final List<CatProduct> productos;
  final int paginaActual;
  final int tamanoPagina;
  final int totalElementos;
  final int totalPaginas;
  final bool tieneSiguiente;
  final bool tieneAnterior;
  final List<String> categoriasDisponibles;

  const CatalogoPaginadoResponse({
    required this.productos,
    required this.paginaActual,
    required this.tamanoPagina,
    required this.totalElementos,
    required this.totalPaginas,
    required this.tieneSiguiente,
    required this.tieneAnterior,
    required this.categoriasDisponibles,
  });

  factory CatalogoPaginadoResponse.fromJson(Map<String, dynamic> json) {
    final rawProducts = json['productos'] as List? ?? const [];
    return CatalogoPaginadoResponse(
      productos: rawProducts
          .whereType<Map<String, dynamic>>()
          .map(CatProduct.fromJson)
          .toList(),
      paginaActual: _toInt(json['paginaActual']),
      tamanoPagina: _toInt(json['tamanoPagina']),
      totalElementos: _toInt(json['totalElementos']),
      totalPaginas: _toInt(json['totalPaginas']),
      tieneSiguiente: json['tieneSiguiente'] == true,
      tieneAnterior: json['tieneAnterior'] == true,
      categoriasDisponibles: _toStringList(json['categoriasDisponibles']),
    );
  }
}

class CuentaResponse {
  final int id;
  final String numeroCuenta;
  final double saldo;
  final String estatus;
  final int? clienteId;
  final String? fechaCreacion;

  const CuentaResponse({
    required this.id,
    required this.numeroCuenta,
    required this.saldo,
    required this.estatus,
    this.clienteId,
    this.fechaCreacion,
  });

  bool get isActiva => estatus.toUpperCase() == 'ACTIVA';

  factory CuentaResponse.fromJson(Map<String, dynamic> json) {
    return CuentaResponse(
      id: _toInt(json['id']),
      numeroCuenta: _toString(json['numeroCuenta']),
      saldo: _toDouble(json['saldo']),
      estatus: _toString(json['estatus'], 'ACTIVA'),
      clienteId: json['clienteId'] != null ? _toInt(json['clienteId']) : null,
      fechaCreacion: json['fechaCreacion']?.toString(),
    );
  }
}

class TransaccionResponse {
  final String folio;
  final String? claveIdempotencia;
  final String? idTransaccionProveedor;
  final String? numAutorizacion;
  final String? codigoRespuesta;
  final String? mensaje;
  final String estatus;
  final String? idServicio;
  final String? nombreServicio;
  final String? idProducto;
  final String? nombreProducto;
  final double monto;
  final double? comision;
  final String? referencia;
  final String? numeroCuenta;
  final double? saldoAnterior;
  final double? saldoPosterior;
  final String? leyendaProducto;
  final String? correoTicket;
  final bool ticketEnviadoCorreo;
  final String? fechaEnvioTicket;
  final String? fechaTransaccion;

  const TransaccionResponse({
    required this.folio,
    this.claveIdempotencia,
    this.idTransaccionProveedor,
    this.numAutorizacion,
    this.codigoRespuesta,
    this.mensaje,
    required this.estatus,
    this.idServicio,
    this.nombreServicio,
    this.idProducto,
    this.nombreProducto,
    required this.monto,
    this.comision,
    this.referencia,
    this.numeroCuenta,
    this.saldoAnterior,
    this.saldoPosterior,
    this.leyendaProducto,
    this.correoTicket,
    this.ticketEnviadoCorreo = false,
    this.fechaEnvioTicket,
    this.fechaTransaccion,
  });

  factory TransaccionResponse.fromJson(Map<String, dynamic> json) {
    return TransaccionResponse(
      folio: _toString(json['folio']),
      claveIdempotencia: json['claveIdempotencia']?.toString(),
      idTransaccionProveedor: json['idTransaccionProveedor']?.toString(),
      numAutorizacion: (json['numAutorizacionProveedor'] ?? json['numAutorizacion'])?.toString(),
      codigoRespuesta: json['codigoRespuesta']?.toString(),
      mensaje: json['mensaje']?.toString(),
      estatus: _toString(json['estatus'], 'DESCONOCIDO'),
      idServicio: json['idServicio']?.toString(),
      nombreServicio: json['nombreServicio']?.toString(),
      idProducto: json['idProducto']?.toString(),
      nombreProducto: json['nombreProducto']?.toString(),
      monto: _toDouble(json['monto']),
      comision: json['comision'] != null ? _toDouble(json['comision']) : null,
      referencia: json['referencia']?.toString(),
      numeroCuenta: json['numeroCuenta']?.toString(),
      saldoAnterior:
          json['saldoAnterior'] != null ? _toDouble(json['saldoAnterior']) : null,
      saldoPosterior: json['saldoPosterior'] != null
          ? _toDouble(json['saldoPosterior'])
          : null,
      leyendaProducto: json['leyendaProducto']?.toString(),
      correoTicket: json['correoTicket']?.toString(),
      ticketEnviadoCorreo: json['ticketEnviadoCorreo'] == true,
      fechaEnvioTicket: json['fechaEnvioTicket']?.toString(),
      fechaTransaccion: json['fechaTransaccion']?.toString(),
    );
  }
}

class HistorialPaginadoResponse {
  final List<TransaccionResponse> operaciones;
  final int paginaActual;
  final int tamanoPagina;
  final int totalElementos;
  final int totalPaginas;
  final bool tieneSiguiente;
  final bool tieneAnterior;

  const HistorialPaginadoResponse({
    required this.operaciones,
    required this.paginaActual,
    required this.tamanoPagina,
    required this.totalElementos,
    required this.totalPaginas,
    required this.tieneSiguiente,
    required this.tieneAnterior,
  });

  factory HistorialPaginadoResponse.fromJson(Map<String, dynamic> json) {
    final rawOps = json['operaciones'] as List? ?? const [];
    return HistorialPaginadoResponse(
      operaciones: rawOps
          .whereType<Map<String, dynamic>>()
          .map(TransaccionResponse.fromJson)
          .toList(),
      paginaActual: _toInt(json['paginaActual']),
      tamanoPagina: _toInt(json['tamanoPagina']),
      totalElementos: _toInt(json['totalElementos']),
      totalPaginas: _toInt(json['totalPaginas']),
      tieneSiguiente: json['tieneSiguiente'] == true,
      tieneAnterior: json['tieneAnterior'] == true,
    );
  }
}

class UsuarioResponse {
  final int id;
  final String correo;
  final String rol;
  final bool activo;
  final int? clienteId;
  final String? clienteNombreCompleto;
  final String? fechaCreacion;

  const UsuarioResponse({
    required this.id,
    required this.correo,
    required this.rol,
    required this.activo,
    this.clienteId,
    this.clienteNombreCompleto,
    this.fechaCreacion,
  });

  factory UsuarioResponse.fromJson(Map<String, dynamic> json) {
    return UsuarioResponse(
      id: _toInt(json['id']),
      correo: _toString(json['correo']),
      rol: _toString(json['rol'], 'ROLE_USER'),
      activo: json['activo'] != false,
      clienteId: json['clienteId'] != null ? _toInt(json['clienteId']) : null,
      clienteNombreCompleto: json['clienteNombreCompleto']?.toString(),
      fechaCreacion: json['fechaCreacion']?.toString(),
    );
  }
}

class ClienteResponse {
  final int id;
  final String nombre;
  final String apellidoPaterno;
  final String apellidoMaterno;
  final String correoElectronico;
  final bool activo;

  const ClienteResponse({
    required this.id,
    required this.nombre,
    required this.apellidoPaterno,
    required this.apellidoMaterno,
    required this.correoElectronico,
    required this.activo,
  });

  String get nombreCompleto =>
      '$nombre $apellidoPaterno $apellidoMaterno'.trim();

  factory ClienteResponse.fromJson(Map<String, dynamic> json) {
    return ClienteResponse(
      id: _toInt(json['id']),
      nombre: _toString(json['nombre']),
      apellidoPaterno: _toString(json['apellidoPaterno']),
      apellidoMaterno: _toString(json['apellidoMaterno']),
      correoElectronico: _toString(json['correoElectronico']),
      activo: json['activo'] != false,
    );
  }
}

class PendingTxInfo {
  final String claveIdempotencia;
  final String? folio;
  final String producto;
  final double monto;
  final String referencia;
  final int timestamp;

  const PendingTxInfo({
    required this.claveIdempotencia,
    this.folio,
    required this.producto,
    required this.monto,
    required this.referencia,
    required this.timestamp,
  });

  Map<String, dynamic> toJson() => {
        'claveIdempotencia': claveIdempotencia,
        'folio': folio,
        'producto': producto,
        'monto': monto,
        'referencia': referencia,
        'timestamp': timestamp,
      };

  factory PendingTxInfo.fromJson(Map<String, dynamic> json) {
    return PendingTxInfo(
      claveIdempotencia: _toString(json['claveIdempotencia']),
      folio: json['folio']?.toString(),
      producto: _toString(json['producto']),
      monto: _toDouble(json['monto']),
      referencia: _toString(json['referencia']),
      timestamp: _toInt(json['timestamp']),
    );
  }
}
