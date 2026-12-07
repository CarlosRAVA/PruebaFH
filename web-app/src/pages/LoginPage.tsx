import React, { useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { QRCodeSVG } from 'qrcode.react';
import {
  AlertCircle,
  Copy,
  KeyRound,
  Layers,
  Lock,
  LogIn,
  Mail,
  Receipt,
  ShieldAlert,
  ShieldCheck,
  Smartphone,
  UserPlus,
} from 'lucide-react';
import { ApiError, authApi } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { OtpCodeInput } from '../components/OtpCodeInput';
import { PasswordInput } from '../components/PasswordInput';
import { RegisterForm } from '../components/RegisterForm';
import { ThemeToggleButton } from '../components/ThemeToggleButton';
import { SesionActivaResponse } from '../types/models';
import { validateEmail } from '../utils/validators';

type LoginStep = 'credentials' | 'totp' | 'recovery';

function obtenerNombreDispositivo(): string {
  const ua = navigator.userAgent || 'Navegador Web';
  if (ua.includes('Edg')) return 'Microsoft Edge Web';
  if (ua.includes('Chrome')) return 'Google Chrome Web';
  if (ua.includes('Firefox')) return 'Mozilla Firefox Web';
  if (ua.includes('Safari')) return 'Apple Safari Web';
  return 'Navegador Web';
}

export const LoginPage: React.FC = () => {
  const { isAuthenticated, establishSession, sessionAlert, clearSessionAlert } = useAuth();
  const { showToast } = useToast();
  const navigate = useNavigate();

  const copiarTexto = async (texto: string, etiqueta: string) => {
    try {
      await navigator.clipboard.writeText(texto);
      showToast(`${etiqueta} copiado al portapapeles.`, 'success');
    } catch {
      showToast(`No se pudo copiar ${etiqueta}.`, 'error');
    }
  };

  const [step, setStep] = useState<LoginStep>('credentials');
  const [authMode, setAuthMode] = useState<'login' | 'register'>('login');
  const [correo, setCorreo] = useState<string>('');
  const [password, setPassword] = useState<string>('');
  const [metodo2fa, setMetodo2fa] = useState<'EMAIL_OTP' | 'TOTP'>('EMAIL_OTP');
  const [metodo2faActivo, setMetodo2faActivo] = useState<'EMAIL_OTP' | 'TOTP'>('EMAIL_OTP');
  const [codigoOtpDemo, setCodigoOtpDemo] = useState<string | null>(null);
  const [codigoOtp, setCodigoOtp] = useState<string>('');
  const [codigoRecuperacion, setCodigoRecuperacion] = useState<string>('');
  const [desafioId, setDesafioId] = useState<string>('');
  const [requiereConfigurarTotp, setRequiereConfigurarTotp] = useState<boolean>(false);
  const [totpSecret, setTotpSecret] = useState<string | null>(null);
  const [otpAuthUrl, setOtpAuthUrl] = useState<string | null>(null);
  const [codigosRecuperacion, setCodigosRecuperacion] = useState<string[] | null>(null);
  const [conflictoSesion, setConflictoSesion] = useState<SesionActivaResponse | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(false);

  if (isAuthenticated) {
    return <Navigate to="/dashboard" replace />;
  }

  const ejecutarLogin = async (forzarCierre: boolean) => {
    setErrorMsg(null);
    setConflictoSesion(null);
    clearSessionAlert();
    setIsLoading(true);

    try {
      const res = await authApi.login({
        correo: correo.trim(),
        password,
        plataforma: 'WEB',
        dispositivo: obtenerNombreDispositivo(),
        metodo2fa,
        forzarCierreSesionPrevia: forzarCierre,
      });

      if (res.requiere2fa && res.desafioId) {
        const metodoResp = res.metodo2fa === 'EMAIL_OTP' || (res.metodo2fa !== 'TOTP' && metodo2fa === 'EMAIL_OTP')
          ? 'EMAIL_OTP'
          : 'TOTP';
        setDesafioId(res.desafioId);
        setMetodo2faActivo(metodoResp);
        setCodigoOtpDemo(res.codigoOtpDemo || null);
        setRequiereConfigurarTotp(Boolean(res.requiereConfigurarTotp));
        setTotpSecret(res.totpSecret || null);
        setOtpAuthUrl(res.otpAuthUrl || null);
        setCodigosRecuperacion(res.codigosRecuperacionGenerados || null);
        setCodigoOtp('');
        setStep('totp');
      } else {
        await establishSession(res);
        navigate('/catalogo', { replace: true });
      }
    } catch (err) {
      if (err instanceof ApiError && err.status === 409 && err.data) {
        setConflictoSesion(err.data as SesionActivaResponse);
        setErrorMsg(err.message);
      } else if (err instanceof ApiError) {
        setErrorMsg(err.message);
      } else {
        setErrorMsg('Error inesperado al intentar iniciar sesión.');
      }
    } finally {
      setIsLoading(false);
    }
  };

  const handleLoginSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    const emailErr = validateEmail(correo);
    if (emailErr) {
      setErrorMsg(emailErr);
      return;
    }
    if (!password) {
      setErrorMsg('Ingresa tu contraseña.');
      return;
    }
    await ejecutarLogin(false);
  };

  const ejecutarVerificar2FA = async (forzarCierre: boolean) => {
    setErrorMsg(null);
    setConflictoSesion(null);
    setIsLoading(true);

    try {
      const res = await authApi.verificar2FA({
        desafioId,
        codigoOtp: codigoOtp.trim(),
        forzarCierreSesionPrevia: forzarCierre,
      });
      await establishSession(res);
      navigate('/catalogo', { replace: true });
    } catch (err) {
      if (err instanceof ApiError && err.status === 409 && err.data) {
        setConflictoSesion(err.data as SesionActivaResponse);
        setErrorMsg(err.message);
      } else if (err instanceof ApiError) {
        setErrorMsg(err.message);
      } else {
        setErrorMsg('No fue posible verificar el código de Google Authenticator.');
      }
    } finally {
      setIsLoading(false);
    }
  };

  const handleVerificar2FASubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (codigoOtp.trim().length !== 6) {
      setErrorMsg('Ingresa el código de verificación de 6 dígitos.');
      return;
    }
    await ejecutarVerificar2FA(false);
  };

  const ejecutarRecuperacion = async (forzarCierre: boolean) => {
    setErrorMsg(null);
    setConflictoSesion(null);
    setIsLoading(true);

    try {
      const res = await authApi.recuperar2FA({
        correo: correo.trim(),
        password,
        codigoRecuperacion: codigoRecuperacion.trim(),
        plataforma: 'WEB',
        dispositivo: obtenerNombreDispositivo(),
        forzarCierreSesionPrevia: forzarCierre,
      });
      await establishSession(res);
      navigate('/catalogo', { replace: true });
    } catch (err) {
      if (err instanceof ApiError && err.status === 409 && err.data) {
        setConflictoSesion(err.data as SesionActivaResponse);
        setErrorMsg(err.message);
      } else if (err instanceof ApiError) {
        setErrorMsg(err.message);
      } else {
        setErrorMsg('Error al validar el código de recuperación.');
      }
    } finally {
      setIsLoading(false);
    }
  };

  const handleRecuperarSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    const emailErr = validateEmail(correo);
    if (emailErr) {
      setErrorMsg(emailErr);
      return;
    }
    if (!password) {
      setErrorMsg('Ingresa tu contraseña actual.');
      return;
    }
    if (!codigoRecuperacion.trim()) {
      setErrorMsg('Ingresa tu código de recuperación.');
      return;
    }
    await ejecutarRecuperacion(false);
  };

  const handleForzarCierre = async () => {
    if (step === 'credentials') {
      await ejecutarLogin(true);
    } else if (step === 'totp') {
      await ejecutarVerificar2FA(true);
    } else {
      await ejecutarRecuperacion(true);
    }
  };

  return (
    <div className="auth-layout auth-layout-showcase">
      <div className="auth-theme-float">
        <ThemeToggleButton />
      </div>

      <div className={`auth-showcase-shell ${authMode === 'register' ? 'is-register' : ''}`}>
        <aside className="auth-hero-panel" aria-label="Beneficios de GestoPago Digital">
          <div className="auth-hero-top">
            <span className="auth-hero-pill">Fintech · Pagos &amp; Recargas</span>
            <div className="auth-hero-brand">
              <div className="brand-icon lg">GP</div>
              <div>
                <strong>GestoPago Digital</strong>
                <span>Ecosistema financiero seguro</span>
              </div>
            </div>
            <h2>Tu plataforma inteligente de pagos y servicios</h2>
            <p className="auth-hero-sub">
              Administra tus cuentas, paga más de 900 servicios oficiales en México y recibe tus comprobantes digitales al instante.
            </p>
          </div>

          <div className="auth-hero-features">
            <div className="auth-hero-feature">
              <div className="auth-hero-icon">
                <Layers size={18} />
              </div>
              <div>
                <strong>903 servicios oficiales</strong>
                <span>Recargas, CFE, agua potable, gobierno, videojuegos y tarjetas de regalo.</span>
              </div>
            </div>
            <div className="auth-hero-feature">
              <div className="auth-hero-icon">
                <Lock size={18} />
              </div>
              <div>
                <strong>Seguridad bancaria 2FA</strong>
                <span>Sesión única protegida con código OTP de 6 dígitos al correo o Authenticator.</span>
              </div>
            </div>
            <div className="auth-hero-feature">
              <div className="auth-hero-icon">
                <Receipt size={18} />
              </div>
              <div>
                <strong>Tickets automáticos al correo</strong>
                <span>Comprobante HTML y PDF con la leyenda e instrucciones completas de cada ítem.</span>
              </div>
            </div>
          </div>
        </aside>

        <div className={`auth-card auth-card-elevated ${authMode === 'register' ? 'auth-card-register-open' : ''}`}>
          <div className="auth-header">
            <div className="brand-icon lg auth-mobile-brand">GP</div>
            <h1>{authMode === 'login' ? 'Bienvenido a GestoPago' : 'Crear cuenta nueva'}</h1>
            <p>
              {authMode === 'login'
                ? 'Inicia sesión para gestionar cuentas, recargas y recibos'
                : 'Alta verificada con cuenta activa ($1,000.00 MXN iniciales) y 2FA'}
            </p>
          </div>

          {step === 'credentials' && (
            <div className="auth-mode-tabs" role="tablist" aria-label="Seleccionar acción de acceso">
              <button
                type="button"
                role="tab"
                aria-selected={authMode === 'login'}
                className={`auth-mode-tab ${authMode === 'login' ? 'active' : ''}`}
                onClick={() => {
                  setAuthMode('login');
                  setErrorMsg(null);
                }}
              >
                <LogIn size={16} />
                <span>Iniciar sesión</span>
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={authMode === 'register'}
                className={`auth-mode-tab ${authMode === 'register' ? 'active' : ''}`}
                onClick={() => {
                  setAuthMode('register');
                  setErrorMsg(null);
                  setConflictoSesion(null);
                }}
              >
                <UserPlus size={16} />
                <span>Crear cuenta</span>
              </button>
            </div>
          )}

          {authMode === 'register' && step === 'credentials' ? (
            <RegisterForm
              compact
              onSuccess={(correoRegistrado) => {
                setCorreo(correoRegistrado);
                setAuthMode('login');
                setStep('credentials');
                setErrorMsg(null);
                showToast(`Cuenta creada para ${correoRegistrado}. Ahora inicia sesión.`, 'success');
              }}
            />
          ) : (
            <>

        {sessionAlert && (
          <div className="alert alert-warning">
            <ShieldAlert size={18} />
            <span>{sessionAlert}</span>
          </div>
        )}

        {errorMsg && !conflictoSesion && (
          <div className="alert alert-danger">
            <AlertCircle size={18} />
            <span>{errorMsg}</span>
          </div>
        )}

        {conflictoSesion && (
          <div className="conflict-card">
            <div className="conflict-title">
              <Smartphone size={20} />
              <strong>Sesión activa detectada en {conflictoSesion.plataforma}</strong>
            </div>
            <p>
              Ya existe una sesión activa en <strong>{conflictoSesion.dispositivo || conflictoSesion.plataforma}</strong>.
              Por seguridad solo se permite una sesión simultánea por usuario.
            </p>
            <button
              type="button"
              className="btn btn-warning full-width"
              disabled={isLoading}
              onClick={handleForzarCierre}
            >
              {isLoading ? 'Cerrando sesión anterior...' : 'Cerrar sesión anterior e ingresar aquí'}
            </button>
          </div>
        )}

        {step === 'credentials' && (
          <form onSubmit={handleLoginSubmit} className="stack-md" noValidate>
            <div className="form-group">
              <label htmlFor="correo">Correo electrónico</label>
              <div className="input-icon">
                <Mail size={18} />
                <input
                  id="correo"
                  type="email"
                  value={correo}
                  onChange={(e) => setCorreo(e.target.value)}
                  placeholder="usuario@empresa.com"
                  autoComplete="email"
                  required
                />
              </div>
            </div>

            <div className="form-group">
              <label htmlFor="password">Contraseña</label>
              <PasswordInput
                id="password"
                value={password}
                onChange={setPassword}
                autoComplete="current-password"
                required
              />
            </div>

            <div className="form-group">
              <label>Método de verificación (6 dígitos)</label>
              <div className="method-toggle-group" role="group" aria-label="Método de verificación 2FA">
                <button
                  type="button"
                  className={`pill ${metodo2fa === 'EMAIL_OTP' ? 'active' : ''}`}
                  onClick={() => setMetodo2fa('EMAIL_OTP')}
                >
                  <Mail size={14} />
                  <span>Código al correo</span>
                </button>
                <button
                  type="button"
                  className={`pill ${metodo2fa === 'TOTP' ? 'active' : ''}`}
                  onClick={() => setMetodo2fa('TOTP')}
                >
                  <Smartphone size={14} />
                  <span>Google Authenticator</span>
                </button>
              </div>
            </div>

            <button type="submit" className="btn btn-primary full-width" disabled={isLoading}>
              {isLoading ? 'Verificando credenciales...' : 'Continuar'}
            </button>

            <div className="auth-footer-links">
              <button
                type="button"
                className="btn-link"
                onClick={() => {
                  setErrorMsg(null);
                  setConflictoSesion(null);
                  setStep('recovery');
                }}
              >
                Usar código de respaldo
              </button>
              <button
                type="button"
                className="btn-link"
                onClick={() => {
                  setErrorMsg(null);
                  setConflictoSesion(null);
                  setAuthMode('register');
                }}
              >
                ¿No tienes cuenta? Crear cuenta
              </button>
            </div>
          </form>
        )}

        {step === 'totp' && (
          <form onSubmit={handleVerificar2FASubmit} className="stack-md" noValidate>
            <div className="totp-banner">
              {metodo2faActivo === 'EMAIL_OTP' ? <Mail size={20} /> : <ShieldCheck size={20} />}
              <span>
                {metodo2faActivo === 'EMAIL_OTP'
                  ? 'Código OTP de 6 dígitos enviado a tu correo'
                  : 'Verificación en dos pasos con Google Authenticator'}
              </span>
            </div>

            {metodo2faActivo === 'EMAIL_OTP' && (
              <div className="qr-setup-box">
                <p className="qr-instructions">
                  Ingresa el código de 6 dígitos que enviamos a <strong>{correo.trim().toLowerCase()}</strong> (vigencia 5 minutos).
                </p>
                {codigoOtpDemo && (
                  <div className="secret-box">
                    <span>Modo desarrollo sin SMTP — Código OTP generado:</span>
                    <code>{codigoOtpDemo}</code>
                  </div>
                )}
                <button
                  type="button"
                  className="btn btn-outline btn-xs"
                  disabled={isLoading}
                  onClick={() => ejecutarLogin(false)}
                >
                  Reenviar código al correo
                </button>
              </div>
            )}

            {metodo2faActivo === 'TOTP' && requiereConfigurarTotp && otpAuthUrl && (
              <div className="qr-setup-box">
                <p className="qr-instructions">
                  Escanea este código QR con la app <strong>Google Authenticator</strong> en tu teléfono:
                </p>
                <div className="qr-wrapper">
                  <QRCodeSVG value={otpAuthUrl} size={172} />
                </div>
                {totpSecret && (
                  <div className="secret-box">
                    <span>Clave manual (Base32):</span>
                    <div className="copy-row">
                      <code>{totpSecret}</code>
                      <button
                        type="button"
                        className="btn btn-outline btn-xs"
                        onClick={() => copiarTexto(totpSecret, 'Secreto Base32')}
                      >
                        <Copy size={13} />
                        <span>Copiar</span>
                      </button>
                    </div>
                  </div>
                )}
              </div>
            )}

            {codigosRecuperacion && codigosRecuperacion.length > 0 && (
              <div className="recovery-box">
                <div className="recovery-header">
                  <strong>Guarda tus códigos de recuperación (un solo uso):</strong>
                  <button
                    type="button"
                    className="btn btn-outline btn-xs"
                    onClick={() => copiarTexto(codigosRecuperacion.join('\n'), 'Códigos de respaldo')}
                  >
                    <Copy size={13} />
                    <span>Copiar todos</span>
                  </button>
                </div>
                <div className="recovery-grid">
                  {codigosRecuperacion.map((code) => (
                    <code key={code}>{code}</code>
                  ))}
                </div>
              </div>
            )}

            <div className="form-group">
              <label htmlFor="codigoOtp">
                {metodo2faActivo === 'EMAIL_OTP'
                  ? 'Código de 6 dígitos enviado por correo'
                  : 'Código de 6 dígitos de Google Authenticator'}
              </label>
              <OtpCodeInput
                id="codigoOtp"
                value={codigoOtp}
                onChange={setCodigoOtp}
                disabled={isLoading}
              />
            </div>

            <button
              type="submit"
              className="btn btn-primary full-width"
              disabled={isLoading || codigoOtp.length !== 6}
            >
              {isLoading ? 'Validando código...' : 'Verificar e iniciar sesión'}
            </button>

            <div className="auth-footer-links">
              <button
                type="button"
                className="btn-link"
                onClick={() => {
                  setErrorMsg(null);
                  setConflictoSesion(null);
                  setStep('recovery');
                }}
              >
                Usar código de respaldo
              </button>
              <button
                type="button"
                className="btn-link"
                onClick={() => {
                  setErrorMsg(null);
                  setConflictoSesion(null);
                  setStep('credentials');
                }}
              >
                Volver
              </button>
            </div>
          </form>
        )}

        {step === 'recovery' && (
          <form onSubmit={handleRecuperarSubmit} className="stack-md" noValidate>
            <div className="totp-banner">
              <KeyRound size={20} />
              <span>Recuperación con código de respaldo 2FA</span>
            </div>

            <div className="form-group">
              <label htmlFor="correoRec">Correo electrónico</label>
              <input
                id="correoRec"
                type="email"
                value={correo}
                onChange={(e) => setCorreo(e.target.value)}
                placeholder="usuario@empresa.com"
                required
              />
            </div>

            <div className="form-group">
              <label htmlFor="passwordRec">Contraseña actual</label>
              <input
                id="passwordRec"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••"
                autoComplete="current-password"
                required
              />
            </div>

            <div className="form-group">
              <label htmlFor="codigoRecuperacion">Código de recuperación de 8 caracteres</label>
              <input
                id="codigoRecuperacion"
                type="text"
                maxLength={20}
                value={codigoRecuperacion}
                onChange={(e) => setCodigoRecuperacion(e.target.value.toUpperCase())}
                placeholder="Ej. ABCD1234"
                required
              />
            </div>

            <button type="submit" className="btn btn-primary full-width" disabled={isLoading}>
              {isLoading ? 'Verificando código...' : 'Recuperar acceso'}
            </button>

            <button
              type="button"
              className="btn-link"
              onClick={() => {
                setErrorMsg(null);
                setConflictoSesion(null);
                setStep('credentials');
              }}
            >
              Volver al inicio de sesión
            </button>
          </form>
        )}
            </>
          )}
        </div>
      </div>
    </div>
  );
};

