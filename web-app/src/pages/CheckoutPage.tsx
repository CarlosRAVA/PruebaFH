import React, { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  Download,
  Lock,
  Mail,
  ShoppingBag,
  ShoppingCart,
  Trash2,
  XCircle,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { getCartItemPrice, useCart } from '../context/CartContext';
import { useToast } from '../context/ToastContext';
import { ApiError, transaccionesApi } from '../services/api';
import { TransaccionResponse } from '../types/models';
import { formatCurrency } from '../utils/format';
import { downloadTransactionReceiptPdf } from '../utils/receiptPdf';
import { resolveServiceFieldConfig, validateServiceInput } from '../utils/validators';

interface BatchResultItem {
  idProducto: string;
  nombreProducto: string;
  monto: number;
  estado: 'exitosa' | 'rechazada' | 'pendiente';
  mensaje: string;
  leyenda?: string;
  tx?: TransaccionResponse;
}

function generarClaveCarrito(idProducto: string): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `WEB-CART-${idProducto}-${crypto.randomUUID()}`;
  }
  return `WEB-CART-${idProducto}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
}

export const CheckoutPage: React.FC = () => {
  const { session, cuentas, refreshCuentas } = useAuth();
  const { items, selectedItems, selectedTotal, removeItem, toggleSelect, updateItem, removeMany, clearCart } = useCart();
  const { showToast } = useToast();

  const [numeroCuenta, setNumeroCuenta] = useState<string>(
    session?.numeroCuenta || cuentas.find((c) => c.estatus.toUpperCase() === 'ACTIVA')?.numeroCuenta || ''
  );
  const [isProcessing, setIsProcessing] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [resultados, setResultados] = useState<BatchResultItem[] | null>(null);
  const inFlightRef = useRef(false);

  useEffect(() => {
    if (!numeroCuenta && cuentas.length > 0) {
      const activa = cuentas.find((c) => c.estatus.toUpperCase() === 'ACTIVA') || cuentas[0];
      setNumeroCuenta(activa.numeroCuenta);
    }
  }, [cuentas, numeroCuenta]);

  const cuentaActual = cuentas.find((c) => c.numeroCuenta === numeroCuenta);
  const cuentaInactiva = cuentaActual ? cuentaActual.estatus.toUpperCase() !== 'ACTIVA' : true;
  const saldoDisponible = cuentaActual ? Number(cuentaActual.saldo) : 0;
  const saldoInsuficiente = cuentaActual ? selectedTotal > saldoDisponible : false;

  useEffect(() => {
    if (!isProcessing) return;
    const handleBeforeUnload = (e: BeforeUnloadEvent) => {
      e.preventDefault();
      e.returnValue = '';
    };
    window.addEventListener('beforeunload', handleBeforeUnload);
    return () => window.removeEventListener('beforeunload', handleBeforeUnload);
  }, [isProcessing]);

  const ejecutarPagoCarrito = async () => {
    if (inFlightRef.current || isProcessing) return;
    setErrorMsg(null);

    if (!numeroCuenta.trim() || !cuentaActual) {
      setErrorMsg('Selecciona una cuenta de cargo válida.');
      return;
    }
    if (cuentaInactiva) {
      setErrorMsg(`La cuenta ${cuentaActual.numeroCuenta} tiene estatus ${cuentaActual.estatus}. Solo puedes pagar desde una cuenta ACTIVA.`);
      return;
    }
    if (selectedItems.length === 0) {
      setErrorMsg('Selecciona al menos un producto para pagar.');
      return;
    }

    for (const item of selectedItems) {
      const refClean = item.referencia.trim();
      const nombreProd = item.product.nombreProducto || item.product.name;
      const campo = resolveServiceFieldConfig(item.product);
      const errCampo = validateServiceInput(refClean, campo);
      if (errCampo) {
        setErrorMsg(`${nombreProd}: ${errCampo}`);
        return;
      }
      const price = getCartItemPrice(item);
      if (!Number.isFinite(price) || price < 1 || price > 50000) {
        setErrorMsg(`El importe de ${nombreProd} debe estar entre $1.00 y $50,000.00 MXN.`);
        return;
      }
    }

    inFlightRef.current = true;
    setIsProcessing(true);

    const batchResults: BatchResultItem[] = [];
    const idsParaRetirar: string[] = [];
    let exitososCount = 0;

    for (const item of selectedItems) {
      const idProd = item.product.idProducto || item.product.id;
      const nombreProd = item.product.nombreProducto || item.product.name;
      const monto = Number(getCartItemPrice(item).toFixed(2));
      const claveIdempotencia = generarClaveCarrito(idProd);

      try {
        const res = await transaccionesApi.pagar({
          claveIdempotencia,
          numeroCuenta: numeroCuenta.trim(),
          idServicio: item.product.idServicio,
          idProducto: idProd,
          monto,
          referencia: item.referencia.trim(),
        });
        exitososCount++;
        idsParaRetirar.push(idProd);
        batchResults.push({
          idProducto: idProd,
          nombreProducto: nombreProd,
          monto,
          estado: 'exitosa',
          mensaje: res.mensaje || 'Autorizada por GestoPago',
          leyenda: res.leyendaProducto || item.product.leyenda || item.product.descripcion,
          tx: res,
        });
      } catch (err) {
        if (err instanceof ApiError && (err.status === 504 || err.status === 409 || (err.status === 502 && (err.data as TransaccionResponse | undefined)?.folio))) {
          // Retiramos también del carrito cualquier operación en conciliación para impedir re-cobros accidentales con un nuevo UUID
          idsParaRetirar.push(idProd);
          const txData = err.data as TransaccionResponse | undefined;
          try {
            sessionStorage.setItem(
              'gp_pending_tx',
              JSON.stringify({
                claveIdempotencia,
                folio: txData?.folio,
                producto: nombreProd,
                monto,
                referencia: item.referencia.trim(),
                timestamp: Date.now(),
              })
            );
          } catch {
            // Ignorar errores de cuota
          }
          batchResults.push({
            idProducto: idProd,
            nombreProducto: nombreProd,
            monto,
            estado: 'pendiente',
            mensaje: `${err.message} (Retirado del carrito para evitar cobro duplicado; consulta el folio antes de reintentar).`,
            tx: txData,
          });
        } else {
          batchResults.push({
            idProducto: idProd,
            nombreProducto: nombreProd,
            monto,
            estado: 'rechazada',
            mensaje: err instanceof ApiError ? err.message : 'Error inesperado al procesar pago.',
            leyenda: item.product.leyenda || item.product.descripcion,
          });
        }
      }
    }

    if (idsParaRetirar.length > 0) {
      removeMany(idsParaRetirar);
    }
    await refreshCuentas();
    setResultados(batchResults);
    setIsProcessing(false);
    inFlightRef.current = false;
    showToast(`Checkout finalizado: ${exitososCount} de ${batchResults.length} pago(s) exitosos.`, exitososCount > 0 ? 'success' : 'info');
  };

  return (
    <div className="page-container">
      <div className="page-header">
        <div>
          <h1>Carrito y Checkout Seguro</h1>
          <p>Cada servicio se ejecuta con su propia clave de idempotencia única (UUID) y protección de saldo</p>
        </div>
        {items.length > 0 && (
          <button type="button" className="btn btn-outline btn-sm" disabled={isProcessing} onClick={clearCart}>
            <Trash2 size={15} />
            <span>Vaciar carrito</span>
          </button>
        )}
      </div>

      {errorMsg && (
        <div className="alert alert-danger" style={{ marginBottom: '1rem' }} role="alert">
          <AlertTriangle size={18} />
          <span>{errorMsg}</span>
        </div>
      )}

      {resultados && (
        <section className="security-card" style={{ marginBottom: '1.25rem' }}>
          <h2>Resumen de Ejecución</h2>
          <div className="stack-sm">
            {resultados.map((r, idx) => (
              <div key={`${r.idProducto}-${idx}`} className="tx-mini-row">
                <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
                  {r.estado === 'exitosa' && <CheckCircle2 size={20} color="var(--success)" />}
                  {r.estado === 'pendiente' && <Clock size={20} color="var(--warning)" />}
                  {r.estado === 'rechazada' && <XCircle size={20} color="var(--danger)" />}
                  <div>
                    <strong>{r.nombreProducto}</strong> — {formatCurrency(r.monto)}
                    <div className="cell-sub">{r.mensaje}</div>
                    {(r.tx?.leyendaProducto || r.leyenda) && (
                      <div className="cell-sub" style={{ marginTop: '0.25rem' }}>
                        <strong>Leyenda:</strong> {r.tx?.leyendaProducto || r.leyenda}
                      </div>
                    )}
                  </div>
                </div>
                {r.tx && r.estado === 'exitosa' && (
                  <div className="card-btn-group">
                    <button
                      type="button"
                      className="btn btn-outline btn-xs"
                      onClick={async () => {
                        try {
                          const upd = await transaccionesApi.reenviarTicket({ folio: r.tx!.folio });
                          showToast(
                            upd.ticketEnviadoCorreo
                              ? `Ticket enviado a ${upd.correoTicket || 'tu correo'}.`
                              : 'Ticket procesado (SMTP no configurado en este entorno).',
                            upd.ticketEnviadoCorreo ? 'success' : 'info'
                          );
                        } catch (err) {
                          showToast(err instanceof ApiError ? err.message : 'No se pudo reenviar.', 'error');
                        }
                      }}
                    >
                      <Mail size={13} />
                      <span>Reenviar ticket</span>
                    </button>
                    <button
                      type="button"
                      className="btn btn-outline btn-xs"
                      onClick={() => downloadTransactionReceiptPdf(r.tx!)}
                    >
                      <Download size={13} />
                      <span>PDF</span>
                    </button>
                  </div>
                )}
              </div>
            ))}
          </div>
        </section>
      )}

      {items.length === 0 ? (
        <div className="empty-panel">
          <ShoppingCart size={36} style={{ marginBottom: '0.6rem', color: 'var(--muted)' }} />
          <p>Tu carrito de pagos está vacío.</p>
          <Link to="/catalogo" className="btn btn-primary btn-sm">
            <ShoppingBag size={15} />
            <span>Explorar catálogo</span>
          </Link>
        </div>
      ) : (
        <div className="checkout-layout">
          <div className="stack-md">
            {items.map((item) => {
              const idProd = item.product.idProducto || item.product.id;
              const esVariable = item.product.tipoFront === '2' || Number(item.product.precio) <= 0;
              return (
                <article key={idProd} className="security-card">
                  <div className="card-heading-between">
                    <label className="checkbox-label">
                      <input
                        type="checkbox"
                        checked={item.selected}
                        disabled={isProcessing}
                        onChange={() => toggleSelect(idProd)}
                      />
                      <strong>{item.product.nombreProducto || item.product.name}</strong>
                      <span className="badge badge-info">{item.product.servicio}</span>
                    </label>
                    <button
                      type="button"
                      className="icon-btn"
                      disabled={isProcessing}
                      onClick={() => removeItem(idProd)}
                      aria-label={`Quitar ${item.product.nombreProducto}`}
                    >
                      <Trash2 size={17} />
                    </button>
                  </div>

                  <div className="form-grid-2">
                    {(() => {
                      const campo = resolveServiceFieldConfig(item.product);
                      const errRef = item.referencia.length > 0 ? validateServiceInput(item.referencia, campo) : null;
                      return (
                        <div className="form-group">
                          <label>{campo.label} *</label>
                          <input
                            type={campo.kind === 'CORREO' ? 'email' : 'text'}
                            inputMode={campo.numericOnly ? 'numeric' : undefined}
                            maxLength={campo.maxLength}
                            className={errRef ? 'input-invalid' : ''}
                            value={item.referencia}
                            disabled={isProcessing}
                            onChange={(e) => {
                              const raw = e.target.value;
                              const next = campo.numericOnly
                                ? raw.replace(/\D/g, '').slice(0, campo.maxLength)
                                : campo.kind === 'REFERENCIA_SERVICIO'
                                  ? raw.replace(/\s+/g, '').slice(0, campo.maxLength)
                                  : raw.slice(0, campo.maxLength);
                              updateItem(idProd, { referencia: next });
                            }}
                            placeholder={campo.placeholder}
                          />
                          {errRef && <span className="field-error">{errRef}</span>}
                        </div>
                      );
                    })()}
                    <div className="form-group">
                      <label>Importe (MXN) {esVariable ? '(Variable)' : '(Fijo)'}</label>
                      <input
                        type="number"
                        step="0.01"
                        min="1"
                        max="50000"
                        readOnly={!esVariable}
                        disabled={isProcessing}
                        className={!esVariable ? 'input-readonly' : ''}
                        value={esVariable ? item.montoVariable : Number(item.product.precio).toFixed(2)}
                        onChange={(e) => updateItem(idProd, { montoVariable: e.target.value })}
                      />
                    </div>
                  </div>
                  {(item.product.leyenda || item.product.descripcion) && (
                    <div className="ticket-legend-box" style={{ marginTop: '0.75rem' }}>
                      <strong>Leyenda del producto</strong>
                      <p>{item.product.leyenda || item.product.descripcion}</p>
                    </div>
                  )}
                </article>
              );
            })}
          </div>

          <aside className="security-card checkout-summary">
            <h2>Resumen de Pago</h2>
            <div className="form-group">
              <label htmlFor="cart-cuenta">Cuenta de cargo</label>
              <select
                id="cart-cuenta"
                value={numeroCuenta}
                disabled={isProcessing}
                onChange={(e) => setNumeroCuenta(e.target.value)}
              >
                {cuentas.map((c) => (
                  <option key={c.id} value={c.numeroCuenta}>
                    {c.numeroCuenta} — {formatCurrency(c.saldo)} ({c.estatus})
                  </option>
                ))}
              </select>
            </div>

            <div className="confirm-box">
              <div className="confirm-row">
                <span>Servicios seleccionados:</span>
                <strong>{selectedItems.length}</strong>
              </div>
              <div className="confirm-row">
                <span>Saldo disponible:</span>
                <strong>{formatCurrency(saldoDisponible)}</strong>
              </div>
              <div className="confirm-row total">
                <span>Total a pagar:</span>
                <strong>{formatCurrency(selectedTotal)}</strong>
              </div>
            </div>

            {cuentaActual && cuentaInactiva && (
              <div className="alert alert-danger">
                <AlertTriangle size={16} />
                <span>La cuenta seleccionada está {cuentaActual.estatus}. Selecciona una cuenta ACTIVA.</span>
              </div>
            )}

            {saldoInsuficiente && (
              <div className="alert alert-danger">
                <AlertTriangle size={16} />
                <span>El total excede tu saldo disponible.</span>
              </div>
            )}

            {isProcessing && (
              <div className="alert alert-warning">
                <Lock size={16} />
                <span>Ejecutando operaciones seguras en GestoPago... No cierres esta página.</span>
              </div>
            )}

            <button
              type="button"
              className="btn btn-primary full-width"
              disabled={isProcessing || selectedItems.length === 0 || saldoInsuficiente || cuentaInactiva}
              onClick={ejecutarPagoCarrito}
            >
              {isProcessing ? 'Procesando carrito...' : `Pagar ${formatCurrency(selectedTotal)}`}
            </button>
          </aside>
        </div>
      )}
    </div>
  );
};
