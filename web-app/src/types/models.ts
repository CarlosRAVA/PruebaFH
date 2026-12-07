export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
  timestamp: string;
  errors?: Record<string, string>;
}

export interface AuthRequest {
  correo: string;
  password: string;
  plataforma?: string;
  dispositivo?: string;
  metodo2fa?: 'EMAIL_OTP' | 'TOTP';
  forzarCierreSesionPrevia?: boolean;
}

export interface AuthResponse {
  token?: string;
  tipoToken?: string;
  expiraEn?: number;
  requiere2fa?: boolean;
  desafioId?: string;
  metodo2fa?: 'EMAIL_OTP' | 'TOTP';
  codigoOtpDemo?: string;
  requiereConfigurarTotp?: boolean;
  totpSecret?: string;
  otpAuthUrl?: string;
  codigosRecuperacionGenerados?: string[];
  sessionId?: string;
  plataforma?: string;
  correo?: string;
  rol?: string;
  clienteId?: number;
  numeroCuenta?: string;
}

export interface Verificar2FARequest {
  desafioId: string;
  codigoOtp: string;
  forzarCierreSesionPrevia?: boolean;
}

export interface Recuperar2FARequest {
  correo: string;
  password: string;
  codigoRecuperacion: string;
  plataforma?: string;
  dispositivo?: string;
  forzarCierreSesionPrevia?: boolean;
}

export interface ConfirmarTotpRequest {
  codigoOtp: string;
}

export interface SesionActivaResponse {
  sessionId: string;
  correo: string;
  plataforma: string;
  dispositivo: string;
  activa: boolean;
  fechaInicio: string;
  fechaExpiracion: string;
}

export interface TotpSetupResponse {
  correo: string;
  totpSecret: string;
  otpAuthUrl: string;
  codigosRecuperacion: string[];
}

export interface CatProduct {
  id: string;
  name: string;
  status: string;
  idServicio: string;
  servicio: string;
  idProducto: string;
  nombreProducto: string;
  descripcion: string;
  precio: number;
  categoria: string;
  tipoFront?: string;
  tipoReferencia?: string;
  leyenda?: string;
  imagenUrl?: string;
  disponible: boolean;
}

export interface ProductoCatalogoRequest {
  page?: number;
  size?: number;
  busqueda?: string;
  categoria?: string;
  idServicio?: string;
  forzarActualizacion?: boolean;
}

export interface ProductoDetalleRequest {
  idServicio?: string;
  idProducto: string;
}

export interface CatalogoPaginadoResponse {
  productos: CatProduct[];
  categoriasDisponibles: string[];
  paginaActual: number;
  tamanoPagina: number;
  totalElementos: number;
  totalPaginas: number;
  tieneSiguiente: boolean;
  tieneAnterior: boolean;
}

export interface TransaccionRequest {
  claveIdempotencia: string;
  numeroCuenta: string;
  idServicio: string;
  idProducto: string;
  monto: number;
  referencia: string;
}

export interface TransaccionConsultaRequest {
  folio?: string;
  claveIdempotencia?: string;
}

export interface TransaccionResponse {
  folio: string;
  claveIdempotencia: string;
  numeroCuenta: string;
  idServicio: string;
  nombreServicio: string;
  idProducto: string;
  nombreProducto: string;
  referencia: string;
  monto: number;
  estatus: string;
  numAutorizacionProveedor?: string;
  mensaje?: string;
  leyendaProducto?: string;
  correoTicket?: string;
  ticketEnviadoCorreo?: boolean;
  fechaEnvioTicket?: string;
  fechaTransaccion: string;
}

export interface HistorialComprasRequest {
  page?: number;
  size?: number;
  numeroCuenta?: string;
  busqueda?: string;
}

export interface HistorialPaginadoResponse {
  operaciones: TransaccionResponse[];
  paginaActual: number;
  tamanoPagina: number;
  totalElementos: number;
  totalPaginas: number;
  tieneSiguiente: boolean;
  tieneAnterior: boolean;
}

export interface CuentaResponse {
  id: number;
  clienteId: number;
  numeroCuenta: string;
  saldo: number;
  estatus: string;
  fechaCreacion: string;
}

export interface DomicilioRequest {
  calle: string;
  numeroExterior: string;
  numeroInterior?: string;
  colonia: string;
  municipio: string;
  estadoId: number;
  codigoPostal: string;
}

export interface ClienteCreateRequest {
  nombre: string;
  segundoNombre?: string;
  apellidoPaterno: string;
  apellidoMaterno: string;
  fechaNacimiento: string;
  curp: string;
  rfc: string;
  sexo: 'Hombre' | 'Mujer' | 'Otro';
  paisNacionalidadId: number;
  estadoCivil: string;
  correoElectronico: string;
  telefonoMovil: number;
  telefonoAlternativo?: number;
  ocupacion: string;
  empresa: string;
  ingresoMensual: number;
  domicilio: DomicilioRequest;
  password: string;
}

export interface ClienteResponse {
  id: number;
  nombre: string;
  segundoNombre?: string;
  apellidoPaterno: string;
  apellidoMaterno: string;
  curp?: string;
  rfc?: string;
  correoElectronico: string;
  telefonoMovil?: number;
  ocupacion?: string;
  empresa?: string;
  activo: boolean;
  fechaCreacion?: string;
}

export interface UsuarioResponse {
  id: number;
  correo: string;
  rol: string;
  activo: boolean;
  clienteId?: number;
  clienteNombreCompleto?: string;
  fechaCreacion?: string;
  fechaActualizacion?: string;
}

export interface TransaccionConciliarRequest {
  folio: string;
  resultadoConfirmado: 'APROBADA' | 'RECHAZADA';
  numAutorizacion?: string;
  motivo: string;
}


