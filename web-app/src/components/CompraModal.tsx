import React, { useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  Download,
  Lock,
  Mail,
  RefreshCw,
  ShieldAlert,
  X,
  XCircle,
} from 'lucide-react';
import { ApiError, productosApi, transaccionesApi } from '../services/api';
import { clearPendingPayment, savePendingPayment } from '../services/pendingPayment';
import { useAuth } from '../context/AuthContext';
import { CatProduct, TransaccionResponse } from '../types/models';
import { downloadTransactionReceiptPdf } from '../utils/receiptPdf';
import { resolveServiceFieldConfig, validateServiceInput } from '../utils/validators';

interface CompraModalProps {
  producto: CatProduct;
  onClose: () => void;
  onSuccess: () => void;
  onPendingChange?: () => void;
}

type CompraEstado =
  | { tipo: 'idle' }
  | { tipo: 'confirmacion' }
  | { tipo: 'exitosa'; data: TransaccionResponse }
  | { tipo: 'rechazada'; mensaje: string }
  | { tipo: 'pendiente'; mensaje: string; folio?: string; claveIdempotencia: string }
  | { tipo: 'error_red'; mensaje: string; claveIdempotencia: string }
  | { tipo: 'no_registrada'; mensaje: string };

function generarClaveIdempotencia(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `WEB-${crypto.randomUUID()}`;
  }
  return `WEB-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export const CompraModal: React.FC<CompraModalProps> = ({
  producto,
  onClose,
  onSuccess,
  onPendingChange,
}) => {
  const { session, cuentas, refreshCuentas } = useAuth();
  const [detalle, setDetalle] = useState<CatProduct>(producto);
  const [cargandoDetalle, setCargandoDetalle] = useState<boolean>(true);
  const [numeroCuenta, setNumeroCuenta] = useState<string>(
    session?.numeroCuenta || cuentas.find((c) => c.estatus.toUpperCase() === 'ACTIVA')?.numeroCuenta || ''
  );
  const [referencia, setReferencia] = useState<string>('');
  const esMontoVariable = detalle.tipoFront === '2' || Number(detalle.precio) <= 0;
  const [montoTexto, setMontoTexto] = useState<string>(
    Number(producto.precio) > 0 ? Number(producto.precio).toFixed(2) : ''
  );
  const [claveIdempotencia, setClaveIdempotencia] = useState<string>(() => generarClaveIdempotencia());
  const [errorForm, setErrorForm] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);
  const [elapsedSeconds, setElapsedSeconds] = useState<number>(0);
  const [isVerificandoEstado, setIsVerificandoEstado] = useState<boolean>(false);
  const [isReenviandoTicket, setIsReenviandoTicket] = useState<boolean>(false);
  const [ticketFeedback, setTicketFeedback] = useState<string | null>(null);
  const [refError, setRefError] = useState<string | null>(null);
  const [montoError, setMontoError] = useState<string | null>(null);
  const [estado, setEstado] = useState<CompraEstado>({ tipo: 'idle' });
  const inFlightRef = useRef<boolean>(false);

  useEffect(() => {
    let active = true;
    const cargarDetalle = async () => {
      try {
        const fresh = await productosApi.detalle({
          idServicio: producto.idServicio,
          idProducto: producto.idProducto || producto.id,
        });
        if (active && fresh) {
          setDetalle(fresh);
          if (Number(fresh.precio) > 0 && fresh.tipoFront !== '2') {
            setMontoTexto(Number(fresh.precio).toFixed(2));
          }
        }
      } catch {
        // Conserva datos previos del catálogo si la verificación en vivo falla
      } finally {
        if (active) setCargandoDetalle(false);
      }
    };
    cargarDetalle();
    return () => {
      active = false;
    };
  }, [producto]);

  useEffect(() => {
    if (!numeroCuenta && cuentas.length > 0) {
      const activa = cuentas.find((c) => c.estatus.toUpperCase() === 'ACTIVA') || cuentas[0];
      setNumeroCuenta(activa.numeroCuenta);
    }
  }, [cuentas, numeroCuenta]);

  useEffect(() => {
    if (!isSubmitting) {
      setElapsedSeconds(0);
      return;
    }
    const timer = window.setInterval(() => {
      setElapsedSeconds((prev) => prev + 1);
    }, 1000);
    return () => window.clearInterval(timer);
  }, [isSubmitting]);

  const montoNumerico = Number(montoTexto);
  const campoServicio = resolveServiceFieldConfig(detalle);

  const validarFormulario = (): boolean => {
    setErrorForm(null);
    if (!numeroCuenta.trim()) {
      setErrorForm('Selecciona una cuenta de cargo válida.');
      return false;
    }
    const errCampo = validateServiceInput(referencia, campoServicio);
    if (errCampo) {
      setRefError(errCampo);
      setErrorForm(errCampo);
      return false;
    }
    if (!montoTexto.trim()) {
      const msg = 'Ingresa el importe a pagar.';
      setMontoError(msg);
      setErrorForm(msg);
      return false;
    }
    if (Number.isNaN(montoNumerico) || montoNumerico < 1 || montoNumerico > 50000) {
      const msg = 'El monto debe estar entre $1.00 y $50,000.00 MXN.';
      setMontoError(msg);
      setErrorForm(msg);
      return false;
    }
    setMontoError(null);
    return true;
  };

  const handleIrAConfirmacion = (e: React.FormEvent) => {
    e.preventDefault();
    if (!validarFormulario()) return;
    setEstado({ tipo: 'confirmacion' });
  };

  const handleIntentarCerrar = () => {
    if (isSubmitting || inFlightRef.current) {
      return;
    }
    onClose();
  };

  const ejecutarCompra = async () => {
    if (inFlightRef.current || isSubmitting) return;
    inFlightRef.current = true;
    setIsSubmitting(true);
    setErrorForm(null);

    const montoRedondeado = Number(montoNumerico.toFixed(2));
    savePendingPayment({
      claveIdempotencia,
      productoNombre: detalle.nombreProducto || detalle.name,
      monto: montoRedondeado,
      creadoEn: new Date().toISOString(),
    });
    onPendingChange?.();

    try {
      const respuesta = await transaccionesApi.pagar({
        claveIdempotencia,
        numeroCuenta: numeroCuenta.trim(),
        idServicio: detalle.idServicio,
        idProducto: detalle.idProducto || detalle.id,
        monto: montoRedondeado,
        referencia: referencia.trim(),
      });
      clearPendingPayment();
      onPendingChange?.();
      setEstado({ tipo: 'exitosa', data: respuesta });
      await refreshCuentas();
      onSuccess();
    } catch (err) {
      if (err instanceof ApiError) {
        const dataObj = err.data as TransaccionResponse | undefined;
        if (err.status === 504 || (err.status === 502 && dataObj?.folio)) {
          savePendingPayment({
            claveIdempotencia,
            folio: dataObj?.folio,
            productoNombre: detalle.nombreProducto || detalle.name,
            monto: montoRedondeado,
            creadoEn: new Date().toISOString(),
          });
          onPendingChange?.();
          setEstado({
            tipo: 'pendiente',
            mensaje: err.message,
            folio: dataObj?.folio,
            claveIdempotencia,
          });
        } else if (err.status === 409) {
          savePendingPayment({
            claveIdempotencia,
            folio: dataObj?.folio,
            productoNombre: detalle.nombreProducto || detalle.name,
            monto: montoRedondeado,
            creadoEn: new Date().toISOString(),
          });
          onPendingChange?.();
          setEstado({
            tipo: 'pendiente',
            mensaje: err.message,
            folio: dataObj?.folio,
            claveIdempotencia,
          });
        } else if (err.status === 0 || err.status === 502) {
          // Si fue error pre-envío (sin folio pero con reembolso confirmado por backend), se trata como rechazada
          if (err.status === 502 && err.message.toLowerCase().includes('reembolsado')) {
            clearPendingPayment();
            onPendingChange?.();
            setEstado({
              tipo: 'rechazada',
              mensaje: err.message,
            });
          } else {
            setEstado({
              tipo: 'error_red',
              mensaje: err.message,
              claveIdempotencia,
            });
          }
        } else {
          clearPendingPayment();
          onPendingChange?.();
          setEstado({
            tipo: 'rechazada',
            mensaje: err.message,
          });
        }
      } else {
        setEstado({
          tipo: 'error_red',
          mensaje: 'Error inesperado al comunicar con el servicio de pagos.',
          claveIdempotencia,
        });
      }
      await refreshCuentas();
    } finally {
      inFlightRef.current = false;
      setIsSubmitting(false);
    }
  };

  const consultarEstadoReal = async (clave: string, folio?: string) => {
    if (isVerificandoEstado) return;
    setIsVerificandoEstado(true);
    setErrorForm(null);
    try {
      const res = await transaccionesApi.consultar({
        folio: folio || undefined,
        claveIdempotencia: clave,
      });
      if (res.estatus === 'EXITOSA' || res.estatus === 'CONCILIADA_EXITOSA') {
        clearPendingPayment();
        onPendingChange?.();
        setEstado({ tipo: 'exitosa', data: res });
        await refreshCuentas();
        onSuccess();
      } else if (res.estatus === 'FALLIDA' || res.estatus === 'CONCILIADA_REEMBOLSADA') {
        clearPendingPayment();
        onPendingChange?.();
        setEstado({
          tipo: 'rechazada',
          mensaje: res.mensaje || `La transacción finalizó con estatus ${res.estatus}. Tu saldo fue reembolsado.`,
        });
        await refreshCuentas();
      } else {
        savePendingPayment({
          claveIdempotencia: clave,
          folio: res.folio,
          productoNombre: res.nombreProducto || detalle.nombreProducto || detalle.name,
          monto: Number(res.monto || montoNumerico),
          creadoEn: new Date().toISOString(),
        });
        onPendingChange?.();
        setEstado({
          tipo: 'pendiente',
          mensaje: `La operación continúa en estatus ${res.estatus}. El servidor protege tu saldo y no permite cobros duplicados.`,
          folio: res.folio,
          claveIdempotencia: clave,
        });
      }
    } catch (err) {
      if (err instanceof ApiError && err.status === 404) {
        clearPendingPayment();
        onPendingChange?.();
        setEstado({
          tipo: 'no_registrada',
          mensaje:
            'Confirmado por el servidor: la transacción no alcanzó a registrarse debido a la interrupción de red. Tu saldo no fue afectado y puedes reintentar de forma segura con una nueva clave.',
        });
      } else if (err instanceof ApiError) {
        setErrorForm(err.message);
      } else {
        setErrorForm('No fue posible verificar el estado en este momento. Intente nuevamente.');
      }
    } finally {
      setIsVerificandoEstado(false);
    }
  };

  const reiniciarNuevaOperacion = () => {
    clearPendingPayment();
    onPendingChange?.();
    setClaveIdempotencia(generarClaveIdempotencia());
    setErrorForm(null);
    setTicketFeedback(null);
    setEstado({ tipo: 'idle' });
  };

  const reenviarTicketCorreo = async (tx: TransaccionResponse) => {
    if (isReenviandoTicket) return;
    setIsReenviandoTicket(true);
    setTicketFeedback(null);
    try {
      const updated = await transaccionesApi.reenviarTicket({ folio: tx.folio });
      setEstado({ tipo: 'exitosa', data: updated });
      setTicketFeedback(
        updated.ticketEnviadoCorreo
          ? `Ticket reenviado a ${updated.correoTicket || session?.correo || 'tu correo'}.`
          : 'Ticket generado; activa SMTP o Webhook en el backend para entrega al correo.'
      );
    } catch (err) {
      setTicketFeedback(err instanceof ApiError ? err.message : 'No se pudo reenviar el ticket.');
    } finally {
      setIsReenviandoTicket(false);
    }
  };

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true">
      <div className="modal-card">
        <div className="modal-header">
          <div>
            <span className="badge badge-info">{detalle.categoria}</span>
            <h2>{detalle.nombreProducto || detalle.name}</h2>
          </div>
          <button
            type="button"
            className="icon-btn"
            disabled={isSubmitting}
            onClick={handleIntentarCerrar}
            aria-label="Cerrar"
            title={isSubmitting ? 'Espere a que termine la transacción' : 'Cerrar'}
          >
            <X size={20} />
          </button>
        </div>

        <div className="modal-body">
          {cargandoDetalle ? (
            <div className="inline-loading">
              <div className="spinner spinner-sm" />
              <span>Validando precio y disponibilidad actual...</span>
            </div>
          ) : (
            <div className="product-summary-box">
              <p className="summary-desc">{detalle.descripcion}</p>
              <div className="summary-meta">
                <span>Servicio: <strong>{detalle.servicio}</strong> (ID {detalle.idServicio})</span>
                <span>Producto ID: <strong>{detalle.idProducto || detalle.id}</strong></span>
              </div>
              {(detalle.leyenda || detalle.descripcion) && (
                <div className="ticket-legend-box" style={{ marginTop: '0.65rem' }}>
                  <strong>Leyenda del producto</strong>
                  <p>{detalle.leyenda || detalle.descripcion}</p>
                </div>
              )}
            </div>
          )}

          {errorForm && (
            <div className="alert alert-danger" role="alert">
              <AlertTriangle size={18} />
              <span>{errorForm}</span>
            </div>
          )}

          {estado.tipo === 'idle' && (
            <form onSubmit={handleIrAConfirmacion} className="stack-md" noValidate>
              <div className="form-group">
                <label htmlFor="numeroCuenta">Cuenta de cargo</label>
                {cuentas.length > 0 ? (
                  <select
                    id="numeroCuenta"
                    value={numeroCuenta}
                    onChange={(e) => setNumeroCuenta(e.target.value)}
                    required
                  >
                    {cuentas.map((c) => (
                      <option key={c.id} value={c.numeroCuenta}>
                        {c.numeroCuenta} — Saldo: ${Number(c.saldo).toFixed(2)} MXN ({c.estatus})
                      </option>
                    ))}
                  </select>
                ) : (
                  <input
                    id="numeroCuenta"
                    type="text"
                    value={numeroCuenta}
                    onChange={(e) => setNumeroCuenta(e.target.value)}
                    placeholder="Número de cuenta de 10 dígitos"
                    maxLength={20}
                    required
                  />
                )}
              </div>

              <div className="form-group">
                <label htmlFor="referencia">{campoServicio.label}</label>
                <input
                  id="referencia"
                  type={campoServicio.kind === 'CORREO' ? 'email' : 'text'}
                  inputMode={campoServicio.numericOnly ? 'numeric' : undefined}
                  className={refError ? 'input-invalid' : ''}
                  value={referencia}
                  onChange={(e) => {
                    const raw = e.target.value;
                    let next = raw;
                    if (campoServicio.numericOnly) {
                      next = raw.replace(/\D/g, '').slice(0, campoServicio.maxLength);
                    } else if (campoServicio.kind === 'REFERENCIA_SERVICIO') {
                      next = raw.replace(/\s+/g, '').slice(0, campoServicio.maxLength);
                    } else {
                      next = raw.slice(0, campoServicio.maxLength);
                    }
                    setReferencia(next);
                    if (next.length > 0 || refError) {
                      setRefError(validateServiceInput(next, campoServicio));
                    }
                  }}
                  onBlur={() => setRefError(validateServiceInput(referencia, campoServicio))}
                  placeholder={campoServicio.placeholder}
                  maxLength={campoServicio.maxLength}
                  required
                />
                {refError ? (
                  <span className="field-error">{refError}</span>
                ) : (
                  <small className="muted">{campoServicio.helperText}</small>
                )}
              </div>

              <div className="form-group">
                <label htmlFor="monto">
                  Importe (MXN) {esMontoVariable ? '(Monto variable)' : '(Precio oficial fijo)'}
                </label>
                <input
                  id="monto"
                  type="number"
                  step="0.01"
                  min="1"
                  max="50000"
                  value={montoTexto}
                  onChange={(e) => {
                    const next = e.target.value;
                    setMontoTexto(next);
                    if (esMontoVariable && (next.length > 0 || montoError)) {
                      const num = Number(next);
                      setMontoError(
                        Number.isNaN(num) || num < 1 || num > 50000
                          ? 'El monto debe estar entre $1.00 y $50,000.00 MXN.'
                          : null
                      );
                    }
                  }}
                  readOnly={!esMontoVariable}
                  className={!esMontoVariable ? 'input-readonly' : montoError ? 'input-invalid' : ''}
                  required
                />
                {montoError && <span className="field-error">{montoError}</span>}
              </div>

              <div className="modal-actions">
                <button type="button" className="btn btn-outline" onClick={handleIntentarCerrar}>
                  Cancelar
                </button>
                <button type="submit" className="btn btn-primary" disabled={cargandoDetalle}>
                  Revisar compra
                </button>
              </div>
            </form>
          )}

          {estado.tipo === 'confirmacion' && (
            <div className="stack-md">
              <div className="confirm-box">
                <h3>Confirme su intención de compra</h3>
                <div className="confirm-row">
                  <span>Producto:</span>
                  <strong>{detalle.nombreProducto}</strong>
                </div>
                <div className="confirm-row">
                  <span>Cuenta de débito:</span>
                  <strong>{numeroCuenta}</strong>
                </div>
                <div className="confirm-row">
                  <span>{campoServicio.shortLabel}:</span>
                  <strong>{referencia}</strong>
                </div>
                <div className="confirm-row total">
                  <span>Total a pagar:</span>
                  <strong>${montoNumerico.toFixed(2)} MXN</strong>
                </div>
                <div className="idempotency-note">
                  Clave única de operación: <code>{claveIdempotencia}</code>
                </div>
              </div>

              {isSubmitting && (
                <div className="alert alert-warning" role="status">
                  <Lock size={18} />
                  <span>
                    Procesando pago seguro con GestoPago{elapsedSeconds > 0 ? ` (${elapsedSeconds}s)` : ''}... No cierres ni recargues esta ventana para evitar duplicidades.
                  </span>
                </div>
              )}

              <div className="modal-actions">
                <button
                  type="button"
                  className="btn btn-outline"
                  disabled={isSubmitting}
                  onClick={() => setEstado({ tipo: 'idle' })}
                >
                  Editar datos
                </button>
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={isSubmitting}
                  onClick={ejecutarCompra}
                >
                  {isSubmitting ? 'Procesando pago...' : 'Confirmar y pagar'}
                </button>
              </div>
            </div>
          )}

          {estado.tipo === 'exitosa' && (
            <div className="result-card result-success">
              <CheckCircle2 size={44} />
              <h3>Compra Exitosa</h3>
              <p>{estado.data.mensaje || 'Operación autorizada por GestoPago.'}</p>

              <div className="ticket-email-pill">
                <Mail size={15} />
                <span>
                  {estado.data.ticketEnviadoCorreo
                    ? `Ticket enviado al correo (${estado.data.correoTicket || session?.correo || 'registrado'})`
                    : `Ticket digital listo (${estado.data.correoTicket || session?.correo || 'correo del titular'})`}
                </span>
              </div>

              <div className="confirm-box">
                <div className="confirm-row">
                  <span>Folio:</span>
                  <strong>{estado.data.folio}</strong>
                </div>
                <div className="confirm-row">
                  <span>Autorización:</span>
                  <strong>{estado.data.numAutorizacionProveedor || 'N/A'}</strong>
                </div>
                <div className="confirm-row">
                  <span>Cuenta:</span>
                  <strong>{estado.data.numeroCuenta}</strong>
                </div>
                <div className="confirm-row">
                  <span>{campoServicio.shortLabel}:</span>
                  <strong>{estado.data.referencia}</strong>
                </div>
                <div className="confirm-row total">
                  <span>Importe:</span>
                  <strong>${Number(estado.data.monto).toFixed(2)} MXN</strong>
                </div>
              </div>

              {(estado.data.leyendaProducto || detalle.leyenda || detalle.descripcion) && (
                <div className="ticket-legend-box">
                  <strong>Leyenda del producto</strong>
                  <p>{estado.data.leyendaProducto || detalle.leyenda || detalle.descripcion}</p>
                </div>
              )}

              {ticketFeedback && <small className="muted">{ticketFeedback}</small>}

              <div className="modal-actions">
                <button
                  type="button"
                  className="btn btn-outline"
                  disabled={isReenviandoTicket}
                  onClick={() => reenviarTicketCorreo(estado.data)}
                >
                  <Mail size={16} />
                  <span>{isReenviandoTicket ? 'Enviando...' : 'Reenviar al correo'}</span>
                </button>
                <button
                  type="button"
                  className="btn btn-outline"
                  onClick={() => downloadTransactionReceiptPdf(estado.data)}
                >
                  <Download size={16} />
                  <span>Descargar PDF</span>
                </button>
                <button type="button" className="btn btn-primary" onClick={handleIntentarCerrar}>
                  Finalizar
                </button>
              </div>
            </div>
          )}

          {estado.tipo === 'rechazada' && (
            <div className="result-card result-danger">
              <XCircle size={44} />
              <h3>Compra Rechazada</h3>
              <p>{estado.mensaje}</p>
              <p className="muted">
                Protección de saldo: tu dinero no fue retenido ni cobrado (si hubo débito preventivo, fue reembolsado automáticamente). Además enviamos el ticket de rechazo con la leyenda a tu correo.
              </p>
              {(detalle.leyenda || detalle.descripcion) && (
                <div className="ticket-legend-box">
                  <strong>Leyenda del producto</strong>
                  <p>{detalle.leyenda || detalle.descripcion}</p>
                </div>
              )}
              <div className="modal-actions">
                <button type="button" className="btn btn-outline" onClick={handleIntentarCerrar}>
                  Cerrar
                </button>
                <button type="button" className="btn btn-primary" onClick={reiniciarNuevaOperacion}>
                  Intentar otra operación
                </button>
              </div>
            </div>
          )}

          {estado.tipo === 'pendiente' && (
            <div className="result-card result-warning">
              <Clock size={44} />
              <h3>Operación Pendiente / En Conciliación</h3>
              <p>{estado.mensaje}</p>
              {estado.folio && (
                <p className="muted">
                  Folio asignado: <strong>{estado.folio}</strong>
                </p>
              )}
              <p className="muted">
                No vuelvas a pagar este servicio todavía. Verifica primero el resultado real en el servidor.
              </p>
              <div className="modal-actions">
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={isVerificandoEstado}
                  onClick={() => consultarEstadoReal(estado.claveIdempotencia, estado.folio)}
                >
                  <RefreshCw size={16} className={isVerificandoEstado ? 'spin-icon' : ''} />
                  <span>{isVerificandoEstado ? 'Consultando...' : 'Verificar estado real'}</span>
                </button>
                <button type="button" className="btn btn-outline" onClick={handleIntentarCerrar}>
                  Cerrar
                </button>
              </div>
            </div>
          )}

          {estado.tipo === 'error_red' && (
            <div className="result-card result-warning">
              <ShieldAlert size={44} />
              <h3>Interrupción de Comunicación</h3>
              <p>{estado.mensaje}</p>
              <p className="muted">
                Antes de volver a cobrar, verifique si la operación alcanzó a procesarse en el servidor.
              </p>
              <div className="modal-actions">
                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={isVerificandoEstado}
                  onClick={() => consultarEstadoReal(estado.claveIdempotencia)}
                >
                  <RefreshCw size={16} className={isVerificandoEstado ? 'spin-icon' : ''} />
                  <span>{isVerificandoEstado ? 'Verificando...' : 'Consultar si se procesó'}</span>
                </button>
                <button type="button" className="btn btn-outline" onClick={handleIntentarCerrar}>
                  Cerrar
                </button>
              </div>
            </div>
          )}

          {estado.tipo === 'no_registrada' && (
            <div className="result-card result-info">
              <ShieldAlert size={44} />
              <h3>Operación No Registrada en Servidor</h3>
              <p>{estado.mensaje}</p>
              <div className="modal-actions">
                <button type="button" className="btn btn-outline" onClick={handleIntentarCerrar}>
                  Cerrar
                </button>
                <button type="button" className="btn btn-primary" onClick={reiniciarNuevaOperacion}>
                  Reintentar con nueva clave
                </button>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
