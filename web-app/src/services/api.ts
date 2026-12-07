import {
  ApiResponse,
  AuthRequest,
  AuthResponse,
  CatalogoPaginadoResponse,
  CatProduct,
  ClienteCreateRequest,
  ClienteResponse,
  ConfirmarTotpRequest,
  CuentaResponse,
  HistorialComprasRequest,
  HistorialPaginadoResponse,
  ProductoCatalogoRequest,
  ProductoDetalleRequest,
  Recuperar2FARequest,
  SesionActivaResponse,
  TotpSetupResponse,
  TransaccionConciliarRequest,
  TransaccionConsultaRequest,
  TransaccionRequest,
  TransaccionResponse,
  UsuarioResponse,
  Verificar2FARequest,
} from '../types/models';

const BASE_URL = (import.meta.env.VITE_API_URL || 'http://localhost:8080').replace(/\/$/, '');
const TOKEN_STORAGE_KEY = 'gp_web_token';
const REQUEST_TIMEOUT_MS = 25000;

export class ApiError extends Error {
  status: number;
  data?: unknown;
  errors?: Record<string, string>;

  constructor(message: string, status: number, data?: unknown, errors?: Record<string, string>) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.data = data;
    this.errors = errors;
  }
}

export function getStoredToken(): string | null {
  return sessionStorage.getItem(TOKEN_STORAGE_KEY);
}

export function setStoredToken(token: string | null): void {
  if (token) {
    sessionStorage.setItem(TOKEN_STORAGE_KEY, token);
  } else {
    sessionStorage.removeItem(TOKEN_STORAGE_KEY);
  }
}

async function request<T>(
  path: string,
  options: {
    method?: string;
    body?: unknown;
    requireAuth?: boolean;
    timeoutMs?: number;
  } = {}
): Promise<T> {
  const { method = 'POST', body, requireAuth = true, timeoutMs = REQUEST_TIMEOUT_MS } = options;

  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  };

  if (requireAuth) {
    const token = getStoredToken();
    if (!token) {
      window.dispatchEvent(new CustomEvent('gestopago:unauthorized', {
        detail: 'No existe una sesión activa. Inicie sesión para continuar.',
      }));
      throw new ApiError('No está autenticado.', 401);
    }
    headers['Authorization'] = `Bearer ${token}`;
  }

  const controller = new AbortController();
  const timerId = window.setTimeout(() => controller.abort(), timeoutMs);

  let response: Response;
  try {
    response = await fetch(`${BASE_URL}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: controller.signal,
    });
  } catch (err) {
    window.clearTimeout(timerId);
    if (err instanceof DOMException && err.name === 'AbortError') {
      throw new ApiError(
        'Tiempo de espera agotado al comunicar con el servidor. Verifique el estado de su operación antes de reintentar.',
        504
      );
    }
    throw new ApiError('No fue posible conectar con el servidor. Verifique su conexión a internet.', 0);
  }

  window.clearTimeout(timerId);

  let parsed: ApiResponse<T> | null = null;
  const text = await response.text();
  if (text) {
    try {
      parsed = JSON.parse(text) as ApiResponse<T>;
    } catch {
      parsed = null;
    }
  }

  if (response.status === 401 && requireAuth) {
    window.dispatchEvent(new CustomEvent('gestopago:unauthorized', {
      detail: parsed?.message || 'Tu sesión expiró o fue cerrada desde otro dispositivo.',
    }));
  }

  if (!response.ok || (parsed && parsed.success === false)) {
    const message = parsed?.message || `Error en la solicitud (HTTP ${response.status})`;
    throw new ApiError(message, response.status, parsed?.data, parsed?.errors);
  }

  if (parsed && 'data' in parsed) {
    return parsed.data;
  }

  return undefined as T;
}

export const authApi = {
  login: (payload: AuthRequest) =>
    request<AuthResponse>('/auth/login', { method: 'POST', body: payload, requireAuth: false }),
  verificar2FA: (payload: Verificar2FARequest) =>
    request<AuthResponse>('/auth/2fa/verificar', { method: 'POST', body: payload, requireAuth: false }),
  recuperar2FA: (payload: Recuperar2FARequest) =>
    request<AuthResponse>('/auth/2fa/recuperar', { method: 'POST', body: payload, requireAuth: false }),
  sesionActual: () =>
    request<SesionActivaResponse>('/auth/sesion-actual', { method: 'POST', requireAuth: true }),
  configurarTotp: () =>
    request<TotpSetupResponse>('/auth/2fa/configurar-totp', { method: 'POST', requireAuth: true }),
  confirmarTotp: (payload: ConfirmarTotpRequest) =>
    request<void>('/auth/2fa/confirmar-totp', { method: 'POST', body: payload, requireAuth: true }),
  regenerarRecuperacion: () =>
    request<string[]>('/auth/2fa/regenerar-recuperacion', { method: 'POST', requireAuth: true }),
  logout: (motivo = 'Cierre manual desde portal web') =>
    request<void>('/auth/logout', { method: 'POST', body: { motivo }, requireAuth: true }),
};

export const productosApi = {
  catalogo: (payload: ProductoCatalogoRequest = {}) =>
    request<CatalogoPaginadoResponse>('/productos/catalogo', {
      method: 'POST',
      body: payload,
      requireAuth: true,
      timeoutMs: 25000,
    }),
  detalle: (payload: ProductoDetalleRequest) =>
    request<CatProduct>('/productos/detalle', { method: 'POST', body: payload, requireAuth: true }),
};

export const transaccionesApi = {
  pagar: (payload: TransaccionRequest) =>
    request<TransaccionResponse>('/transacciones/pagar', {
      method: 'POST',
      body: payload,
      requireAuth: true,
      timeoutMs: 35000,
    }),
  consultar: (payload: TransaccionConsultaRequest) =>
    request<TransaccionResponse>('/transacciones/consultar', { method: 'POST', body: payload, requireAuth: true }),
  historial: (payload: HistorialComprasRequest = {}) =>
    request<HistorialPaginadoResponse>('/transacciones/historial', { method: 'POST', body: payload, requireAuth: true }),
  reenviarTicket: (payload: TransaccionConsultaRequest) =>
    request<TransaccionResponse>('/transacciones/ticket/reenviar', { method: 'POST', body: payload, requireAuth: true }),
};

export const cuentasApi = {
  buscarPorCliente: (clienteId?: number) =>
    request<CuentaResponse[]>('/cuentas/buscar', {
      method: 'POST',
      body: clienteId ? { clienteId } : {},
      requireAuth: true,
    }),
  crear: (clienteId: number) =>
    request<CuentaResponse>('/cuentas', {
      method: 'POST',
      body: { clienteId },
      requireAuth: true,
    }),
  actualizarEstatus: (numeroCuenta: string, estatus: string) =>
    request<CuentaResponse>('/cuentas/estatus', {
      method: 'PATCH',
      body: { numeroCuenta, estatus },
      requireAuth: true,
    }),
};

export const clientesApi = {
  registrar: (payload: ClienteCreateRequest) =>
    request<ClienteResponse>('/clientes', {
      method: 'POST',
      body: payload,
      requireAuth: false,
    }),
  buscar: (filtros: { nombre?: string; correoElectronico?: string; activo?: boolean } = {}) =>
    request<ClienteResponse[]>('/clientes/buscar', {
      method: 'POST',
      body: filtros,
      requireAuth: true,
    }),
};

export const usuariosApi = {
  perfil: () =>
    request<UsuarioResponse>('/usuarios/perfil', {
      method: 'GET',
      requireAuth: true,
    }),
  actualizar: (payload: { correo: string; nuevoCorreo?: string; password?: string }) =>
    request<UsuarioResponse>('/usuarios', {
      method: 'PUT',
      body: payload,
      requireAuth: true,
    }),
  buscar: (filtros: { correo?: string; activo?: boolean } = {}) =>
    request<UsuarioResponse[]>('/usuarios/buscar', {
      method: 'POST',
      body: filtros,
      requireAuth: true,
    }),
  cambiarEstatus: (correo: string, activo: boolean) =>
    request<UsuarioResponse>('/usuarios/estatus', {
      method: 'PATCH',
      body: { correo, activo },
      requireAuth: true,
    }),
};

export const adminApi = {
  conciliar: (payload: TransaccionConciliarRequest) =>
    request<TransaccionResponse>('/transacciones/conciliar', {
      method: 'POST',
      body: payload,
      requireAuth: true,
    }),
};


