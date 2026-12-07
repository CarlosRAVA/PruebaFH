import React, { useCallback, useEffect, useState } from 'react';
import { ChevronLeft, ChevronRight, Download, Eye, Mail, RefreshCw, Search, X } from 'lucide-react';
import { ApiError, transaccionesApi } from '../services/api';
import { useToast } from '../context/ToastContext';
import { StatusBadge } from '../components/StatusBadge';
import { HistorialPaginadoResponse, TransaccionResponse } from '../types/models';
import { downloadTransactionReceiptPdf } from '../utils/receiptPdf';

function formatearFecha(fechaIso: string): string {
  if (!fechaIso) return 'N/A';
  const d = new Date(fechaIso);
  if (Number.isNaN(d.getTime())) return fechaIso;
  return d.toLocaleString('es-MX', {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export const HistorialPage: React.FC = () => {
  const { showToast } = useToast();
  const [historial, setHistorial] = useState<HistorialPaginadoResponse | null>(null);
  const [page, setPage] = useState<number>(0);
  const [busquedaInput, setBusquedaInput] = useState<string>('');
  const [busquedaAplicada, setBusquedaAplicada] = useState<string>('');
  const [filtroEstatus, setFiltroEstatus] = useState<'TODAS' | 'EXITOSAS' | 'RECHAZADAS'>('TODAS');
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [detalleModal, setDetalleModal] = useState<TransaccionResponse | null>(null);
  const [cargandoDetalle, setCargandoDetalle] = useState<boolean>(false);
  const [reenviandoTicket, setReenviandoTicket] = useState<boolean>(false);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setPage(0);
      setBusquedaAplicada(busquedaInput.trim());
    }, 350);
    return () => window.clearTimeout(timer);
  }, [busquedaInput]);

  const cargarHistorial = useCallback(async () => {
    setIsLoading(true);
    setErrorMsg(null);
    try {
      const res = await transaccionesApi.historial({
        page,
        size: 10,
        busqueda: busquedaAplicada || undefined,
      });
      setHistorial(res);
    } catch (err) {
      if (err instanceof ApiError) {
        setErrorMsg(err.message);
      } else {
        setErrorMsg('No fue posible consultar el historial de compras.');
      }
    } finally {
      setIsLoading(false);
    }
  }, [page, busquedaAplicada]);

  useEffect(() => {
    cargarHistorial();
  }, [cargarHistorial]);

  const verDetalle = async (folio: string) => {
    setCargandoDetalle(true);
    try {
      const res = await transaccionesApi.consultar({ folio });
      setDetalleModal(res);
    } catch (err) {
      if (err instanceof ApiError) {
        setErrorMsg(err.message);
      }
    } finally {
      setCargandoDetalle(false);
    }
  };

  const handleReenviarTicket = async (folio: string) => {
    if (reenviandoTicket) return;
    setReenviandoTicket(true);
    try {
      const res = await transaccionesApi.reenviarTicket({ folio });
      setDetalleModal(res);
      showToast(
        res.ticketEnviadoCorreo
          ? `Ticket enviado a ${res.correoTicket || 'tu correo electrónico'}.`
          : 'Ticket generado; verifica la configuración SMTP/Webhook en el servidor.',
        res.ticketEnviadoCorreo ? 'success' : 'info'
      );
    } catch (err) {
      showToast(err instanceof ApiError ? err.message : 'No fue posible reenviar el ticket.', 'error');
    } finally {
      setReenviandoTicket(false);
    }
  };

  const operacionesVisibles = (historial?.operaciones || []).filter((op) => {
    if (filtroEstatus === 'EXITOSAS') {
      return op.estatus === 'EXITOSA' || op.estatus === 'CONCILIADA_EXITOSA';
    }
    if (filtroEstatus === 'RECHAZADAS') {
      return op.estatus === 'FALLIDA' || op.estatus === 'CONCILIADA_REEMBOLSADA';
    }
    return true;
  });

  return (
    <div className="page-container">
      <div className="page-header">
        <div>
          <h1>Historial de Operaciones</h1>
          <p>Compras exitosas, rechazadas (reembolsadas) y pendientes asociadas a tu usuario</p>
        </div>
        <button type="button" className="btn btn-outline" disabled={isLoading} onClick={cargarHistorial}>
          <RefreshCw size={16} />
          <span>Actualizar</span>
        </button>
      </div>

      <div className="filters-bar">
        <div className="search-box">
          <Search size={18} />
          <input
            type="text"
            value={busquedaInput}
            onChange={(e) => setBusquedaInput(e.target.value)}
            placeholder="Buscar por folio, producto, servicio o autorización..."
          />
        </div>
        <div className="category-pills" role="tablist" aria-label="Filtrar por estatus">
          <button
            type="button"
            className={`pill ${filtroEstatus === 'TODAS' ? 'active' : ''}`}
            onClick={() => setFiltroEstatus('TODAS')}
          >
            Todas
          </button>
          <button
            type="button"
            className={`pill ${filtroEstatus === 'EXITOSAS' ? 'active' : ''}`}
            onClick={() => setFiltroEstatus('EXITOSAS')}
          >
            Exitosas
          </button>
          <button
            type="button"
            className={`pill ${filtroEstatus === 'RECHAZADAS' ? 'active' : ''}`}
            onClick={() => setFiltroEstatus('RECHAZADAS')}
          >
            Rechazadas
          </button>
        </div>
      </div>

      {errorMsg && (
        <div className="error-panel">
          <p>{errorMsg}</p>
          <button type="button" className="btn btn-primary btn-sm" onClick={cargarHistorial}>
            Reintentar
          </button>
        </div>
      )}

      {isLoading ? (
        <div className="loading-panel">
          <div className="spinner" />
          <p>Consultando operaciones exitosas...</p>
        </div>
      ) : !historial || operacionesVisibles.length === 0 ? (
        <div className="empty-panel">
          <p>No tienes operaciones registradas con este filtro.</p>
        </div>
      ) : (
        <>
          <div className="table-responsive">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Fecha y hora</th>
                  <th>Producto / Servicio</th>
                  <th>Folio</th>
                  <th>Referencia</th>
                  <th>Importe</th>
                  <th>Estatus</th>
                  <th>Detalle</th>
                </tr>
              </thead>
              <tbody>
                {operacionesVisibles.map((op) => (
                  <tr key={op.folio}>
                    <td>{formatearFecha(op.fechaTransaccion)}</td>
                    <td>
                      <div className="cell-main">{op.nombreProducto}</div>
                      <div className="cell-sub">{op.nombreServicio}</div>
                    </td>
                    <td>
                      <code>{op.folio}</code>
                    </td>
                    <td>{op.referencia}</td>
                    <td>
                      <strong>${Number(op.monto).toFixed(2)} MXN</strong>
                    </td>
                    <td>
                      <StatusBadge status={op.estatus} />
                    </td>
                    <td>
                      <div className="card-btn-group">
                        <button
                          type="button"
                          className="btn btn-outline btn-sm"
                          disabled={cargandoDetalle}
                          onClick={() => verDetalle(op.folio)}
                        >
                          <Eye size={15} />
                          <span>Ver</span>
                        </button>
                        <button
                          type="button"
                          className="btn btn-outline btn-sm"
                          title="Descargar comprobante PDF"
                          onClick={() => {
                            downloadTransactionReceiptPdf(op);
                            showToast(`Comprobante PDF descargado (${op.folio}).`, 'success');
                          }}
                        >
                          <Download size={15} />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="pagination-bar">
            <button
              type="button"
              className="btn btn-outline btn-sm"
              disabled={!historial.tieneAnterior}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
            >
              <ChevronLeft size={16} />
              <span>Anterior</span>
            </button>
            <span className="pagination-info">
              Página {historial.paginaActual + 1} de {Math.max(1, historial.totalPaginas)} ({historial.totalElementos} operaciones)
            </span>
            <button
              type="button"
              className="btn btn-outline btn-sm"
              disabled={!historial.tieneSiguiente}
              onClick={() => setPage((p) => p + 1)}
            >
              <span>Siguiente</span>
              <ChevronRight size={16} />
            </button>
          </div>
        </>
      )}

      {detalleModal && (
        <div className="modal-backdrop" role="dialog" aria-modal="true">
          <div className="modal-card">
            <div className="modal-header">
              <div>
                <span
                  className={`badge ${
                    detalleModal.estatus === 'FALLIDA' || detalleModal.estatus === 'CONCILIADA_REEMBOLSADA'
                      ? 'badge-danger'
                      : detalleModal.estatus === 'EN_CONCILIACION' || detalleModal.estatus === 'PROCESANDO'
                        ? 'badge-warning'
                        : 'badge-success'
                  }`}
                >
                  {detalleModal.estatus}
                </span>
                <h2>Detalle de Compra</h2>
              </div>
              <button type="button" className="icon-btn" onClick={() => setDetalleModal(null)}>
                <X size={20} />
              </button>
            </div>
            <div className="modal-body">
              <div className="confirm-box">
                <div className="confirm-row">
                  <span>Folio:</span>
                  <strong>{detalleModal.folio}</strong>
                </div>
                <div className="confirm-row">
                  <span>Fecha y hora:</span>
                  <strong>{formatearFecha(detalleModal.fechaTransaccion)}</strong>
                </div>
                <div className="confirm-row">
                  <span>Servicio:</span>
                  <strong>{detalleModal.nombreServicio}</strong>
                </div>
                <div className="confirm-row">
                  <span>Producto:</span>
                  <strong>{detalleModal.nombreProducto}</strong>
                </div>
                <div className="confirm-row">
                  <span>Cuenta:</span>
                  <strong>{detalleModal.numeroCuenta}</strong>
                </div>
                <div className="confirm-row">
                  <span>Referencia:</span>
                  <strong>{detalleModal.referencia}</strong>
                </div>
                <div className="confirm-row">
                  <span>Autorización GestoPago:</span>
                  <strong>{detalleModal.numAutorizacionProveedor || 'N/A'}</strong>
                </div>
                <div className="confirm-row total">
                  <span>Importe:</span>
                  <strong>${Number(detalleModal.monto).toFixed(2)} MXN</strong>
                </div>
              </div>
              {detalleModal.mensaje &&
                detalleModal.estatus !== 'EXITOSA' &&
                detalleModal.estatus !== 'CONCILIADA_EXITOSA' && (
                <div
                  className={`alert ${
                    detalleModal.estatus === 'FALLIDA' || detalleModal.estatus === 'CONCILIADA_REEMBOLSADA'
                      ? 'alert-danger'
                      : 'alert-warning'
                  }`}
                  style={{ marginBottom: '0.85rem' }}
                >
                  <span>{detalleModal.mensaje}</span>
                </div>
              )}
              <div className="ticket-email-pill" style={{ marginBottom: '0.85rem' }}>
                <Mail size={15} />
                <span>
                  {detalleModal.ticketEnviadoCorreo
                    ? `Ticket enviado al correo (${detalleModal.correoTicket || 'titular'})`
                    : 'Ticket digital disponible para envío por correo'}
                </span>
              </div>
              {detalleModal.leyendaProducto && (
                <div className="ticket-legend-box" style={{ marginBottom: '0.85rem' }}>
                  <strong>Leyenda del producto</strong>
                  <p>{detalleModal.leyendaProducto}</p>
                </div>
              )}
              <div className="modal-actions">
                <button
                  type="button"
                  className="btn btn-outline"
                  disabled={reenviandoTicket}
                  onClick={() => handleReenviarTicket(detalleModal.folio)}
                >
                  <Mail size={16} />
                  <span>{reenviandoTicket ? 'Enviando...' : 'Reenviar al correo'}</span>
                </button>
                <button
                  type="button"
                  className="btn btn-outline"
                  onClick={() => {
                    downloadTransactionReceiptPdf(detalleModal);
                    showToast(`Comprobante PDF descargado (${detalleModal.folio}).`, 'success');
                  }}
                >
                  <Download size={16} />
                  <span>Descargar PDF</span>
                </button>
                <button type="button" className="btn btn-primary" onClick={() => setDetalleModal(null)}>
                  Cerrar
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

