import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { authApi, cuentasApi, getStoredToken, setStoredToken } from '../services/api';
import { AuthResponse, CuentaResponse } from '../types/models';

const SESSION_META_KEY = 'gp_web_session';

export interface SessionInfo {
  correo: string;
  rol: string;
  plataforma: string;
  sessionId: string;
  clienteId?: number;
  numeroCuenta?: string;
}

interface AuthContextValue {
  session: SessionInfo | null;
  cuentas: CuentaResponse[];
  isAuthenticated: boolean;
  isInitializing: boolean;
  sessionAlert: string | null;
  clearSessionAlert: () => void;
  establishSession: (authResponse: AuthResponse) => Promise<void>;
  refreshCuentas: () => Promise<void>;
  logout: (motivo?: string) => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

function readStoredSession(): SessionInfo | null {
  const raw = sessionStorage.getItem(SESSION_META_KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as SessionInfo;
  } catch {
    return null;
  }
}

function saveStoredSession(info: SessionInfo | null): void {
  if (info) {
    sessionStorage.setItem(SESSION_META_KEY, JSON.stringify(info));
  } else {
    sessionStorage.removeItem(SESSION_META_KEY);
  }
}

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [session, setSession] = useState<SessionInfo | null>(() => readStoredSession());
  const [cuentas, setCuentas] = useState<CuentaResponse[]>([]);
  const [isInitializing, setIsInitializing] = useState<boolean>(true);
  const [sessionAlert, setSessionAlert] = useState<string | null>(null);

  const clearLocalAuth = useCallback((alertMessage: string | null = null) => {
    setStoredToken(null);
    saveStoredSession(null);
    try {
      sessionStorage.removeItem('gp_web_cart');
      sessionStorage.removeItem('gp_pending_tx');
    } catch {
      // Ignorar errores de almacenamiento
    }
    window.dispatchEvent(new Event('gestopago:logout'));
    setSession(null);
    setCuentas([]);
    if (alertMessage) {
      setSessionAlert(alertMessage);
    }
  }, []);

  const loadCuentas = useCallback(async (clienteId?: number) => {
    if (!clienteId) {
      setCuentas([]);
      return;
    }
    try {
      const result = await cuentasApi.buscarPorCliente(clienteId);
      setCuentas(result || []);
    } catch {
      setCuentas([]);
    }
  }, []);

  useEffect(() => {
    const handleUnauthorized = (event: Event) => {
      const custom = event as CustomEvent<string>;
      clearLocalAuth(custom.detail || 'Tu sesión expiró o fue cerrada desde otro dispositivo.');
    };
    window.addEventListener('gestopago:unauthorized', handleUnauthorized);
    return () => {
      window.removeEventListener('gestopago:unauthorized', handleUnauthorized);
    };
  }, [clearLocalAuth]);

  useEffect(() => {
    let active = true;
    const verifyOnStartup = async () => {
      const token = getStoredToken();
      const saved = readStoredSession();
      if (!token || !saved) {
        clearLocalAuth(null);
        if (active) setIsInitializing(false);
        return;
      }
      try {
        await authApi.sesionActual();
        if (active) {
          setSession(saved);
          await loadCuentas(saved.clienteId);
        }
      } catch {
        if (active) {
          clearLocalAuth('Tu sesión previa ya no es válida en el servidor.');
        }
      } finally {
        if (active) setIsInitializing(false);
      }
    };
    verifyOnStartup();
    return () => {
      active = false;
    };
  }, [clearLocalAuth, loadCuentas]);

  useEffect(() => {
    if (isInitializing || !session || !getStoredToken()) {
      return;
    }

    let checking = false;
    const checkSessionAlive = async () => {
      if (checking || !getStoredToken()) return;
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return;
      checking = true;
      try {
        await authApi.sesionActual();
      } catch {
        // Si el servidor responde 401 (sesión cerrada en otro dispositivo), api.ts dispara 'gestopago:unauthorized'
        // y clearLocalAuth redirige automáticamente al Login sin recargar la página.
      } finally {
        checking = false;
      }
    };

    const intervalId = window.setInterval(checkSessionAlive, 4000);
    const handleFocus = () => {
      void checkSessionAlive();
    };
    const handleVisibility = () => {
      if (document.visibilityState === 'visible') {
        void checkSessionAlive();
      }
    };

    window.addEventListener('focus', handleFocus);
    document.addEventListener('visibilitychange', handleVisibility);

    return () => {
      window.clearInterval(intervalId);
      window.removeEventListener('focus', handleFocus);
      document.removeEventListener('visibilitychange', handleVisibility);
    };
  }, [isInitializing, session]);

  const establishSession = useCallback(async (authResponse: AuthResponse) => {
    if (!authResponse.token || !authResponse.sessionId || !authResponse.correo) {
      throw new Error('La respuesta de autenticación no contiene una sesión válida.');
    }
    setStoredToken(authResponse.token);
    const info: SessionInfo = {
      correo: authResponse.correo,
      rol: authResponse.rol || 'ROLE_USER',
      plataforma: authResponse.plataforma || 'WEB',
      sessionId: authResponse.sessionId,
      clienteId: authResponse.clienteId,
      numeroCuenta: authResponse.numeroCuenta,
    };
    saveStoredSession(info);
    setSession(info);
    setSessionAlert(null);
    await loadCuentas(info.clienteId);
  }, [loadCuentas]);

  const refreshCuentas = useCallback(async () => {
    if (session?.clienteId) {
      await loadCuentas(session.clienteId);
    }
  }, [session?.clienteId, loadCuentas]);

  const logout = useCallback(async (motivo = 'Cierre de sesión manual desde Web') => {
    try {
      if (getStoredToken()) {
        await authApi.logout(motivo);
      }
    } catch {
    } finally {
      clearLocalAuth(null);
    }
  }, [clearLocalAuth]);

  const clearSessionAlert = useCallback(() => {
    setSessionAlert(null);
  }, []);

  return (
    <AuthContext.Provider
      value={{
        session,
        cuentas,
        isAuthenticated: Boolean(session && getStoredToken()),
        isInitializing,
        sessionAlert,
        clearSessionAlert,
        establishSession,
        refreshCuentas,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth debe utilizarse dentro de AuthProvider.');
  }
  return ctx;
}

