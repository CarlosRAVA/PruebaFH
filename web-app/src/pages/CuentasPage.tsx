import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { CreditCard, Eye, EyeOff, RefreshCw, ShoppingBag, Wallet } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { StatusBadge } from '../components/StatusBadge';
import { formatCurrency, formatDateTime, maskAccountNumber } from '../utils/format';

export const CuentasPage: React.FC = () => {
  const { cuentas, refreshCuentas } = useAuth();
  const { showToast } = useToast();
  const [refreshing, setRefreshing] = useState(false);
  const [mostrarNumeros, setMostrarNumeros] = useState(false);

  const saldoTotal = cuentas.reduce((sum, c) => sum + (Number(c.saldo) || 0), 0);

  const handleRefresh = async () => {
    setRefreshing(true);
    try {
      await refreshCuentas();
      showToast('Saldos actualizados desde el servidor.', 'success');
    } finally {
      setRefreshing(false);
    }
  };

  return (
    <div className="page-container">
      <div className="page-header">
        <div>
          <h1>Mis Cuentas Bancarias</h1>
          <p>Consulta tus cuentas autorizadas, saldos disponibles en tiempo real y estatus operativo</p>
        </div>
        <div className="card-btn-group">
          <button
            type="button"
            className="btn btn-outline"
            onClick={() => setMostrarNumeros((prev) => !prev)}
          >
            {mostrarNumeros ? <EyeOff size={16} /> : <Eye size={16} />}
            <span>{mostrarNumeros ? 'Ocultar números' : 'Mostrar números'}</span>
          </button>
          <button type="button" className="btn btn-outline" disabled={refreshing} onClick={handleRefresh}>
            <RefreshCw size={16} className={refreshing ? 'spin-icon' : ''} />
            <span>Actualizar saldos</span>
          </button>
        </div>
      </div>

      <div className="kpi-strip">
        <div className="kpi-card">
          <Wallet size={20} />
          <div>
            <span className="kpi-label">Saldo consolidado</span>
            <strong>{formatCurrency(saldoTotal)}</strong>
          </div>
        </div>
        <div className="kpi-card">
          <CreditCard size={20} />
          <div>
            <span className="kpi-label">Cuentas registradas</span>
            <strong>{cuentas.length}</strong>
          </div>
        </div>
      </div>

      {cuentas.length === 0 ? (
        <div className="empty-panel">
          <p>No tienes cuentas bancarias vinculadas actualmente.</p>
        </div>
      ) : (
        <div className="products-grid">
          {cuentas.map((cuenta) => (
            <article key={cuenta.id} className="product-card">
              <div className="product-meta-row">
                <span className="product-service">Cuenta de débito</span>
                <StatusBadge status={cuenta.estatus} />
              </div>

              <div className="product-card-body">
                <h3>{mostrarNumeros ? cuenta.numeroCuenta : maskAccountNumber(cuenta.numeroCuenta)}</h3>
                <p>Apertura: {formatDateTime(cuenta.fechaCreacion)}</p>
              </div>

              <div className="product-card-footer">
                <div className="product-price">
                  <strong>{formatCurrency(cuenta.saldo)}</strong>
                </div>
                <Link to="/catalogo" className="btn btn-primary btn-sm">
                  <ShoppingBag size={15} />
                  <span>Usar en pago</span>
                </Link>
              </div>
            </article>
          ))}
        </div>
      )}
    </div>
  );
};
