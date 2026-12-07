import React, { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  CreditCard,
  Download,
  RefreshCw,
  Shield,
  Users,
  Wrench,
} from 'lucide-react';
import { adminApi, ApiError, clientesApi, cuentasApi, transaccionesApi, usuariosApi } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { StatusBadge } from '../components/StatusBadge';
import { ClienteResponse, CuentaResponse, TransaccionResponse, UsuarioResponse } from '../types/models';
import { formatCurrency, formatDateTime } from '../utils/format';
import { downloadTransactionReceiptPdf } from '../utils/receiptPdf';

type AdminTab = 'transacciones' | 'usuarios' | 'cuentas';

export const AdminPage: React.FC = () => {
  const { session } = useAuth();
  const { showToast } = useToast();
  const [tab, setTab] = useState<AdminTab>('transacciones');
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const [transacciones, setTransacciones] = useState<TransaccionResponse[]>([]);
  const [usuarios, setUsuarios] = useState<UsuarioResponse[]>([]);
  const [clientes, setClientes] = useState<ClienteResponse[]>([]);
  const [cuentas, setCuentas] = useState<CuentaResponse[]>([]);

  // Formulario de conciliación manual
  const [folioConciliar, setFolioConciliar] = useState('');
  const [resultadoConciliar, setResultadoConciliar] = useState<'APROBADA' | 'RECHAZADA'>('APROBADA');
  const [numAutorizacion, setNumAutorizacion] = useState('');
  const [motivoConciliar, setMotivoConciliar] = useState('');
  const [conciliando, setConciliando] = useState(false);

  const cargarTab = useCallback(async (target: AdminTab) => {
    setLoading(true);
    setErrorMsg(null);
    try {
      if (target === 'transacciones') {
        const res = await transaccionesApi.historial({ page: 0, size: 20 });
        setTransacciones(res.operaciones || []);
      } else if (target === 'usuarios') {
        const [u, c] = await Promise.all([usuariosApi.buscar({}), clientesApi.buscar({})]);
        setUsuarios(u || []);
        setClientes(c || []);
      } else {
        const acc = await cuentasApi.buscarPorCliente();
        setCuentas(acc || []);
      }
    } catch (err) {
      if (err instanceof ApiError) setErrorMsg(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    cargarTab(tab);
  }, [tab, cargarTab]);

  const handleConciliar = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    const folioLimpio = folioConciliar.trim();
    const motivoLimpio = motivoConciliar.trim();
    if (!folioLimpio) {
      setErrorMsg('El folio de la transacción es obligatorio.');
      return;
    }
    if (motivoLimpio.length < 5) {
      setErrorMsg('Ingresa un motivo de auditoría descriptivo (mínimo 5 caracteres).');
      return;
    }
    const accionDesc =
      resultadoConciliar === 'APROBADA'
        ? 'CONFIRMAR EL DÉBITO (APROBADA)'
        : 'REEMBOLSAR EL SALDO AL CLIENTE (RECHAZADA)';
    if (!window.confirm(`¿Confirmas conciliar el folio ${folioLimpio} para ${accionDesc}? Esta acción es irreversible.`)) {
      return;
    }

    setConciliando(true);
    try {
      const res = await adminApi.conciliar({
        folio: folioLimpio,
        resultadoConfirmado: resultadoConciliar,
        numAutorizacion: numAutorizacion.trim() || undefined,
        motivo: motivoLimpio,
      });
      showToast(`Folio ${res.folio} conciliado como ${res.estatus}.`, 'success');
      setFolioConciliar('');
      setNumAutorizacion('');
      setMotivoConciliar('');
      await cargarTab('transacciones');
    } catch (err) {
      if (err instanceof ApiError) setErrorMsg(err.message);
    } finally {
      setConciliando(false);
    }
  };

  const toggleUsuarioActivo = async (u: UsuarioResponse) => {
    if (session?.correo && u.correo.toLowerCase() === session.correo.toLowerCase()) {
      showToast('No puedes desactivar tu propia cuenta de administrador activa.', 'error');
      return;
    }
    const accion = u.activo ? 'desactivar y revocar las sesiones activas de' : 'reactivar';
    if (!window.confirm(`¿Seguro que deseas ${accion} ${u.correo}?`)) {
      return;
    }
    try {
      await usuariosApi.cambiarEstatus(u.correo, !u.activo);
      showToast(`Usuario ${u.correo} ${!u.activo ? 'activado' : 'desactivado'}.`, 'success');
      await cargarTab('usuarios');
    } catch (err) {
      if (err instanceof ApiError) showToast(err.message, 'error');
    }
  };

  const toggleCuentaEstatus = async (c: CuentaResponse) => {
    const nuevo = c.estatus.toUpperCase() === 'ACTIVA' ? 'BLOQUEADA' : 'ACTIVA';
    if (!window.confirm(`¿Confirmas cambiar el estatus de la cuenta ${c.numeroCuenta} a ${nuevo}?`)) {
      return;
    }
    try {
      await cuentasApi.actualizarEstatus(c.numeroCuenta, nuevo);
      showToast(`Cuenta ${c.numeroCuenta} actualizada a ${nuevo}.`, 'success');
      await cargarTab('cuentas');
    } catch (err) {
      if (err instanceof ApiError) showToast(err.message, 'error');
    }
  };

  return (
    <div className="page-container">
      <div className="page-header">
        <div>
          <h1>Panel de Administración</h1>
          <p>Auditoría global, conciliación de timeouts, gestión de usuarios y cuentas (ROLE_ADMIN)</p>
        </div>
        <button type="button" className="btn btn-outline" disabled={loading} onClick={() => cargarTab(tab)}>
          <RefreshCw size={16} className={loading ? 'spin-icon' : ''} />
          <span>Actualizar</span>
        </button>
      </div>

      <div className="category-pills" style={{ marginBottom: '1.25rem' }}>
        <button
          type="button"
          className={`pill ${tab === 'transacciones' ? 'active' : ''}`}
          onClick={() => setTab('transacciones')}
        >
          <Wrench size={14} style={{ marginRight: 6, verticalAlign: 'middle' }} />
          Conciliación y Transacciones
        </button>
        <button
          type="button"
          className={`pill ${tab === 'usuarios' ? 'active' : ''}`}
          onClick={() => setTab('usuarios')}
        >
          <Users size={14} style={{ marginRight: 6, verticalAlign: 'middle' }} />
          Usuarios y Clientes
        </button>
        <button
          type="button"
          className={`pill ${tab === 'cuentas' ? 'active' : ''}`}
          onClick={() => setTab('cuentas')}
        >
          <CreditCard size={14} style={{ marginRight: 6, verticalAlign: 'middle' }} />
          Cuentas Bancarias
        </button>
      </div>

      {errorMsg && (
        <div className="alert alert-danger" style={{ marginBottom: '1rem' }}>
          <AlertCircle size={18} />
          <span>{errorMsg}</span>
        </div>
      )}

      {tab === 'transacciones' && (
        <div className="stack-md">
          <section className="security-card">
            <div className="card-heading">
              <Shield size={20} />
              <h2>Conciliar Transacción en Timeout (`EN_CONCILIACION`)</h2>
            </div>
            <form onSubmit={handleConciliar} className="form-grid-2" noValidate>
              <div className="form-group">
                <label htmlFor="adm-folio">Folio de transacción *</label>
                <input
                  id="adm-folio"
                  value={folioConciliar}
                  onChange={(e) => setFolioConciliar(e.target.value)}
                  placeholder="TX-20261130..."
                  required
                />
              </div>
              <div className="form-group">
                <label htmlFor="adm-res">Resultado verificado en GestoPago *</label>
                <select
                  id="adm-res"
                  value={resultadoConciliar}
                  onChange={(e) => setResultadoConciliar(e.target.value as 'APROBADA' | 'RECHAZADA')}
                >
                  <option value="APROBADA">APROBADA (confirmar débito)</option>
                  <option value="RECHAZADA">RECHAZADA (reembolsar saldo)</option>
                </select>
              </div>
              <div className="form-group">
                <label htmlFor="adm-aut">Número de autorización (si fue aprobada)</label>
                <input
                  id="adm-aut"
                  value={numAutorizacion}
                  onChange={(e) => setNumAutorizacion(e.target.value)}
                  placeholder="AUT-..."
                />
              </div>
              <div className="form-group">
                <label htmlFor="adm-mot">Motivo de auditoría *</label>
                <input
                  id="adm-mot"
                  value={motivoConciliar}
                  onChange={(e) => setMotivoConciliar(e.target.value)}
                  placeholder="Verificado en portal de GestoPago"
                  required
                />
              </div>
              <div style={{ gridColumn: '1 / -1' }}>
                <button type="submit" className="btn btn-primary" disabled={conciliando}>
                  <CheckCircle2 size={16} />
                  <span>{conciliando ? 'Conciliando...' : 'Ejecutar conciliación'}</span>
                </button>
              </div>
            </form>
          </section>

          <section className="security-card">
            <h2>Últimas Operaciones Exitosas Globales ({transacciones.length})</h2>
            <div className="table-responsive">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Fecha</th>
                    <th>Folio</th>
                    <th>Producto</th>
                    <th>Cuenta</th>
                    <th>Importe</th>
                    <th>Estatus</th>
                    <th>PDF</th>
                  </tr>
                </thead>
                <tbody>
                  {transacciones.map((tx) => (
                    <tr key={tx.folio}>
                      <td>{formatDateTime(tx.fechaTransaccion)}</td>
                      <td><code>{tx.folio}</code></td>
                      <td>{tx.nombreProducto}</td>
                      <td>{tx.numeroCuenta}</td>
                      <td><strong>{formatCurrency(tx.monto)}</strong></td>
                      <td><StatusBadge status={tx.estatus} /></td>
                      <td>
                        <button type="button" className="btn btn-outline btn-xs" onClick={() => downloadTransactionReceiptPdf(tx)}>
                          <Download size={13} />
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        </div>
      )}

      {tab === 'usuarios' && (
        <div className="stack-md">
          <section className="security-card">
            <h2>Usuarios del Sistema ({usuarios.length})</h2>
            <div className="table-responsive">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>Correo</th>
                    <th>Rol</th>
                    <th>Estatus</th>
                    <th>Acción</th>
                  </tr>
                </thead>
                <tbody>
                  {usuarios.map((u) => (
                    <tr key={u.id}>
                      <td>{u.id}</td>
                      <td>{u.correo}</td>
                      <td><span className="badge badge-info">{u.rol}</span></td>
                      <td><StatusBadge status={u.activo ? 'ACTIVA' : 'INACTIVA'} /></td>
                      <td>
                        {session?.correo && u.correo.toLowerCase() === session.correo.toLowerCase() ? (
                          <span className="muted">Tu cuenta</span>
                        ) : (
                          <button type="button" className="btn btn-outline btn-xs" onClick={() => toggleUsuarioActivo(u)}>
                            {u.activo ? 'Desactivar' : 'Activar'}
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>

          <section className="security-card">
            <h2>Clientes Registrados ({clientes.length})</h2>
            <div className="table-responsive">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>Nombre</th>
                    <th>Correo</th>
                    <th>Estatus</th>
                  </tr>
                </thead>
                <tbody>
                  {clientes.map((c) => (
                    <tr key={c.id}>
                      <td>{c.id}</td>
                      <td>{`${c.nombre} ${c.apellidoPaterno} ${c.apellidoMaterno}`}</td>
                      <td>{c.correoElectronico}</td>
                      <td><StatusBadge status={c.activo ? 'ACTIVA' : 'INACTIVA'} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        </div>
      )}

      {tab === 'cuentas' && (
        <section className="security-card">
          <h2>Cuentas Bancarias ({cuentas.length})</h2>
          <div className="table-responsive">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Número</th>
                  <th>Cliente ID</th>
                  <th>Saldo</th>
                  <th>Estatus</th>
                  <th>Acción</th>
                </tr>
              </thead>
              <tbody>
                {cuentas.map((c) => (
                  <tr key={c.id}>
                    <td><code>{c.numeroCuenta}</code></td>
                    <td>{c.clienteId}</td>
                    <td><strong>{formatCurrency(c.saldo)}</strong></td>
                    <td><StatusBadge status={c.estatus} /></td>
                    <td>
                      <button type="button" className="btn btn-outline btn-xs" onClick={() => toggleCuentaEstatus(c)}>
                        {c.estatus.toUpperCase() === 'ACTIVA' ? 'Bloquear' : 'Activar'}
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}
    </div>
  );
};
