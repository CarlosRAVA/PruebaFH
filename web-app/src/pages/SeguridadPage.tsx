import React, { useEffect, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { Copy, KeyRound, RefreshCw, ShieldCheck, Smartphone } from 'lucide-react';
import { ApiError, authApi } from '../services/api';
import { useToast } from '../context/ToastContext';
import { OtpCodeInput } from '../components/OtpCodeInput';
import { SesionActivaResponse, TotpSetupResponse } from '../types/models';

export const SeguridadPage: React.FC = () => {
  const { showToast } = useToast();
  const [sesion, setSesion] = useState<SesionActivaResponse | null>(null);
  const [totpSetup, setTotpSetup] = useState<TotpSetupResponse | null>(null);
  const [codigoConfirmacion, setCodigoConfirmacion] = useState<string>('');
  const [codigosRecuperacion, setCodigosRecuperacion] = useState<string[] | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isUpdating, setIsUpdating] = useState<boolean>(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [infoMsg, setInfoMsg] = useState<string | null>(null);

  const cargarSesion = async () => {
    setIsLoading(true);
    setErrorMsg(null);
    try {
      const data = await authApi.sesionActual();
      setSesion(data);
    } catch (err) {
      if (err instanceof ApiError) {
        setErrorMsg(err.message);
      }
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    cargarSesion();
  }, []);

  const handleRotarTotp = async () => {
    setIsUpdating(true);
    setErrorMsg(null);
    setInfoMsg(null);
    try {
      const setup = await authApi.configurarTotp();
      setTotpSetup(setup);
      setCodigoConfirmacion('');
      setCodigosRecuperacion(setup.codigosRecuperacion);
      setInfoMsg('Se generó un nuevo secreto de Google Authenticator. Escanéalo en tu teléfono y confírmalo ingresando el código de 6 dígitos.');
    } catch (err) {
      if (err instanceof ApiError) setErrorMsg(err.message);
    } finally {
      setIsUpdating(false);
    }
  };

  const handleConfirmarTotp = async (e: React.FormEvent) => {
    e.preventDefault();
    if (codigoConfirmacion.trim().length !== 6) {
      setErrorMsg('Ingresa el código de 6 dígitos de Google Authenticator.');
      return;
    }
    setIsUpdating(true);
    setErrorMsg(null);
    setInfoMsg(null);
    try {
      await authApi.confirmarTotp({ codigoOtp: codigoConfirmacion.trim() });
      setTotpSetup(null);
      setCodigoConfirmacion('');
      setInfoMsg('Google Authenticator verificado y confirmado correctamente en el servidor.');
      showToast('Google Authenticator confirmado correctamente.', 'success');
    } catch (err) {
      if (err instanceof ApiError) setErrorMsg(err.message);
    } finally {
      setIsUpdating(false);
    }
  };

  const copiar = async (texto: string, etiqueta: string) => {
    try {
      await navigator.clipboard.writeText(texto);
      showToast(`${etiqueta} copiado al portapapeles.`, 'success');
    } catch {
      showToast(`No se pudo copiar ${etiqueta}.`, 'error');
    }
  };

  const handleRegenerarCodigos = async () => {
    setIsUpdating(true);
    setErrorMsg(null);
    setInfoMsg(null);
    try {
      const codigos = await authApi.regenerarRecuperacion();
      setCodigosRecuperacion(codigos);
      setInfoMsg('Se generaron 5 nuevos códigos de recuperación. Los anteriores fueron invalidados.');
    } catch (err) {
      if (err instanceof ApiError) setErrorMsg(err.message);
    } finally {
      setIsUpdating(false);
    }
  };

  return (
    <div className="page-container">
      <div className="page-header">
        <div>
          <h1>Seguridad de Sesión y Google Authenticator</h1>
          <p>Control centralizado de sesión única en servidor y autenticación multifactor</p>
        </div>
        <button type="button" className="btn btn-outline" disabled={isLoading} onClick={cargarSesion}>
          <RefreshCw size={16} />
          <span>Verificar sesión</span>
        </button>
      </div>

      {errorMsg && <div className="alert alert-danger">{errorMsg}</div>}
      {infoMsg && <div className="alert alert-success">{infoMsg}</div>}

      <div className="security-grid">
        <section className="security-card">
          <div className="card-heading">
            <Smartphone size={22} />
            <h2>Sesión Única Activa</h2>
          </div>

          {isLoading ? (
            <div className="inline-loading">
              <div className="spinner spinner-sm" />
              <span>Consultando servidor...</span>
            </div>
          ) : sesion ? (
            <div className="confirm-box">
              <div className="confirm-row">
                <span>Correo:</span>
                <strong>{sesion.correo}</strong>
              </div>
              <div className="confirm-row">
                <span>Plataforma activa:</span>
                <span className="badge badge-info">{sesion.plataforma}</span>
              </div>
              <div className="confirm-row">
                <span>Dispositivo:</span>
                <strong>{sesion.dispositivo}</strong>
              </div>
              <div className="confirm-row">
                <span>Session ID:</span>
                <code>{sesion.sessionId}</code>
              </div>
              <div className="confirm-row">
                <span>Inicio:</span>
                <strong>{new Date(sesion.fechaInicio).toLocaleString('es-MX')}</strong>
              </div>
              <div className="confirm-row">
                <span>Expiración:</span>
                <strong>{new Date(sesion.fechaExpiracion).toLocaleString('es-MX')}</strong>
              </div>
            </div>
          ) : (
            <p className="muted">No se encontró información de la sesión actual.</p>
          )}
        </section>

        <section className="security-card">
          <div className="card-heading">
            <ShieldCheck size={22} />
            <h2>Google Authenticator (2FA)</h2>
          </div>
          <p className="muted">
            Si cambiaste de teléfono o deseas rotar la llave secreta TOTP, genera un nuevo código QR y nuevos códigos de respaldo.
          </p>

          <div className="security-actions">
            <button type="button" className="btn btn-primary" disabled={isUpdating} onClick={handleRotarTotp}>
              <ShieldCheck size={16} />
              <span>Rotar QR de Google Authenticator</span>
            </button>
            <button type="button" className="btn btn-outline" disabled={isUpdating} onClick={handleRegenerarCodigos}>
              <KeyRound size={16} />
              <span>Regenerar códigos de respaldo</span>
            </button>
          </div>

          {totpSetup && (
            <div className="qr-setup-box">
              <div className="qr-wrapper">
                <QRCodeSVG value={totpSetup.otpAuthUrl} size={172} />
              </div>
              <div className="secret-box">
                <span>Nueva clave Base32:</span>
                <div className="copy-row">
                  <code>{totpSetup.totpSecret}</code>
                  <button
                    type="button"
                    className="btn btn-outline btn-xs"
                    onClick={() => copiar(totpSetup.totpSecret, 'Clave Base32')}
                  >
                    <Copy size={13} />
                    <span>Copiar</span>
                  </button>
                </div>
              </div>
              <form onSubmit={handleConfirmarTotp} className="stack-md" style={{ marginTop: '1rem' }} noValidate>
                <div className="form-group">
                  <label htmlFor="codigoConfirmacion">Confirmar con código de 6 dígitos</label>
                  <OtpCodeInput
                    id="codigoConfirmacion"
                    value={codigoConfirmacion}
                    onChange={setCodigoConfirmacion}
                    disabled={isUpdating}
                  />
                </div>
                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={isUpdating || codigoConfirmacion.length !== 6}
                >
                  {isUpdating ? 'Confirmando...' : 'Confirmar Google Authenticator'}
                </button>
              </form>
            </div>
          )}

          {codigosRecuperacion && codigosRecuperacion.length > 0 && (
            <div className="recovery-box">
              <strong>Nuevos códigos de respaldo (un solo uso):</strong>
              <div className="recovery-grid">
                {codigosRecuperacion.map((c) => (
                  <code key={c}>{c}</code>
                ))}
              </div>
            </div>
          )}
        </section>
      </div>
    </div>
  );
};

