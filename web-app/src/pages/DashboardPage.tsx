import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  CreditCard,
  Download,
  History,
  ShieldCheck,
  ShoppingBag,
  ShoppingCart,
  Wallet,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { useToast } from '../context/ToastContext';
import { transaccionesApi } from '../services/api';
import { StatusBadge } from '../components/StatusBadge';
import { TransaccionResponse } from '../types/models';
import { formatCurrency, formatDateTime } from '../utils/format';
import { downloadTransactionReceiptPdf } from '../utils/receiptPdf';

export const DashboardPage: React.FC = () => {
  const { session, cuentas, refreshCuentas } = useAuth();
  const { totalCount } = useCart();
  const { showToast } = useToast();
  const [recientes, setRecientes] = useState<TransaccionResponse[]>([]);
  const [totalExitosas, setTotalExitosas] = useState<number>(0);
  const [loading, setLoading] = useState<boolean>(true);

  useEffect(() => {
    let active = true;
    const cargar = async () => {
      try {
        await refreshCuentas();
        const hist = await transaccionesApi.historial({ page: 0, size: 5 });
        if (active) {
          setRecientes(hist.operaciones || []);
          setTotalExitosas(hist.totalElementos || 0);
        }
      } catch {
        // Ignorar errores silenciosos en dashboard
      } finally {
        if (active) setLoading(false);
      }
    };
    cargar();
    return () => {
      active = false;
    };
  }, [refreshCuentas]);

  const saldoTotal = cuentas.reduce((sum, c) => sum + (Number(c.saldo) || 0), 0);

  const handleDescargarPdf = (tx: TransaccionResponse) => {
    downloadTransactionReceiptPdf(tx);
    showToast(`Comprobante PDF descargado (${tx.folio}).`, 'success');
  };

  return (
    <div className="page-container">
      <div className="page-header">
        <div>
          <h1>Bienvenido, {session?.correo}</h1>
          <p>Resumen financiero, cuentas activas y actividad reciente en GestoPago Digital</p>
        </div>
        <div className="card-btn-group">
          <Link to="/cuentas" className="btn btn-outline">
            <Wallet size={16} />
            <span>Mis cuentas</span>
          </Link>
          <Link to="/catalogo" className="btn btn-primary">
            <ShoppingBag size={16} />
            <span>Pagar o recargar</span>
          </Link>
        </div>
      </div>

      <div className="dashboard-hero-grid">
        <div className="hero-balance-card">
          <span className="hero-eyebrow">Saldo total disponible</span>
          <strong className="hero-amount">{formatCurrency(saldoTotal)}</strong>
          <div className="hero-footer">
            <span>{cuentas.length} cuenta(s) vinculada(s)</span>
            <span className="badge badge-info">{session?.plataforma || 'WEB'} · 2FA Activo</span>
          </div>
        </div>

        <div className="dash-stat-card">
          <div className="dash-stat-top">
            <History size={20} />
            <span>Compras exitosas</span>
          </div>
          <strong>{loading ? '...' : totalExitosas}</strong>
          <Link to="/historial" className="dash-link">
            Ver historial completo <ArrowRight size={14} />
          </Link>
        </div>

        <div className="dash-stat-card">
          <div className="dash-stat-top">
            <ShoppingCart size={20} />
            <span>Carrito de pagos</span>
          </div>
          <strong>{totalCount} producto(s)</strong>
          <Link to="/carrito" className="dash-link">
            Ir al checkout <ArrowRight size={14} />
          </Link>
        </div>

        <div className="dash-stat-card">
          <div className="dash-stat-top">
            <ShieldCheck size={20} />
            <span>Seguridad 2FA</span>
          </div>
          <strong>Sesión Única</strong>
          <Link to="/seguridad" className="dash-link">
            Administrar Google Authenticator <ArrowRight size={14} />
          </Link>
        </div>
      </div>

      <div className="dashboard-two-col">
        <section className="security-card">
          <div className="card-heading-between">
            <div className="card-heading">
              <CreditCard size={20} />
              <h2>Cuentas Asociadas</h2>
            </div>
            <Link to="/cuentas" className="dash-link">
              Ver todas <ArrowRight size={14} />
            </Link>
          </div>

          {cuentas.length === 0 ? (
            <p className="muted">No hay cuentas vinculadas a tu usuario todavía.</p>
          ) : (
            <div className="stack-sm">
              {cuentas.map((c) => (
                <div key={c.id} className="account-mini-row">
                  <div>
                    <code>{c.numeroCuenta}</code>
                    <div style={{ marginTop: 4 }}>
                      <StatusBadge status={c.estatus} />
                    </div>
                  </div>
                  <strong className="account-balance">{formatCurrency(c.saldo)}</strong>
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="security-card">
          <div className="card-heading-between">
            <div className="card-heading">
              <History size={20} />
              <h2>Últimas Compras Exitosas</h2>
            </div>
            <Link to="/historial" className="dash-link">
              Historial <ArrowRight size={14} />
            </Link>
          </div>

          {loading ? (
            <div className="inline-loading">
              <div className="spinner spinner-sm" />
              <span>Cargando operaciones recientes...</span>
            </div>
          ) : recientes.length === 0 ? (
            <div className="empty-inline">
              <p className="muted">Aún no registras compras exitosas.</p>
              <Link to="/catalogo" className="btn btn-primary btn-sm">
                Explorar catálogo
              </Link>
            </div>
          ) : (
            <div className="stack-sm">
              {recientes.map((op) => (
                <div key={op.folio} className="tx-mini-row">
                  <div>
                    <strong>{op.nombreProducto}</strong>
                    <div className="cell-sub">
                      {formatDateTime(op.fechaTransaccion)} · <code>{op.folio}</code>
                    </div>
                  </div>
                  <div className="tx-mini-right">
                    <strong>{formatCurrency(op.monto)}</strong>
                    <button
                      type="button"
                      className="btn btn-outline btn-xs"
                      onClick={() => handleDescargarPdf(op)}
                      title="Descargar comprobante PDF"
                    >
                      <Download size={13} />
                      <span>PDF</span>
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  );
};
