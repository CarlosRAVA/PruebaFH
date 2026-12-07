import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AlertCircle, KeyRound, ShieldCheck, User } from 'lucide-react';
import { ApiError, usuariosApi } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { PasswordInput } from '../components/PasswordInput';
import { StatusBadge } from '../components/StatusBadge';
import { UsuarioResponse } from '../types/models';
import { formatDateTime } from '../utils/format';
import { validateStrongPassword } from '../utils/validators';

export const PerfilPage: React.FC = () => {
  const { logout } = useAuth();
  const { showToast } = useToast();
  const navigate = useNavigate();

  const [perfil, setPerfil] = useState<UsuarioResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [saving, setSaving] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    usuariosApi
      .perfil()
      .then((res) => {
        if (active) setPerfil(res);
      })
      .catch((err) => {
        if (active && err instanceof ApiError) setErrorMsg(err.message);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  const handleChangePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    const pwErr = validateStrongPassword(newPassword);
    if (pwErr) {
      setErrorMsg(pwErr);
      return;
    }
    if (!confirmPassword) {
      setErrorMsg('Confirma tu nueva contraseña.');
      return;
    }
    if (newPassword !== confirmPassword) {
      setErrorMsg('Las contraseñas no coinciden.');
      return;
    }
    if (!perfil) return;

    setSaving(true);
    try {
      await usuariosApi.actualizar({ correo: perfil.correo, password: newPassword });
      showToast('Contraseña actualizada. Por seguridad se cerrará tu sesión para iniciar de nuevo.', 'success');
      await logout('Cambio de contraseña desde perfil');
      navigate('/login', { replace: true });
    } catch (err) {
      if (err instanceof ApiError) setErrorMsg(err.message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="page-container">
      <div className="page-header">
        <div>
          <h1>Mi Perfil</h1>
          <p>Información de tu cuenta autenticada y administración segura de contraseña</p>
        </div>
      </div>

      {errorMsg && (
        <div className="alert alert-danger" style={{ marginBottom: '1rem' }}>
          <AlertCircle size={18} />
          <span>{errorMsg}</span>
        </div>
      )}

      <div className="security-grid">
        <section className="security-card">
          <div className="card-heading">
            <User size={20} />
            <h2>Identidad de Usuario</h2>
          </div>

          {loading ? (
            <div className="inline-loading">
              <div className="spinner spinner-sm" />
              <span>Consultando perfil...</span>
            </div>
          ) : perfil ? (
            <div className="confirm-box">
              <div className="confirm-row">
                <span>Correo electrónico:</span>
                <strong>{perfil.correo}</strong>
              </div>
              {perfil.clienteNombreCompleto && (
                <div className="confirm-row">
                  <span>Titular:</span>
                  <strong>{perfil.clienteNombreCompleto}</strong>
                </div>
              )}
              <div className="confirm-row">
                <span>Rol asignado:</span>
                <span className="badge badge-info">{perfil.rol}</span>
              </div>
              <div className="confirm-row">
                <span>Estatus:</span>
                <StatusBadge status={perfil.activo ? 'ACTIVA' : 'INACTIVA'} />
              </div>
              <div className="confirm-row">
                <span>Registro:</span>
                <strong>{formatDateTime(perfil.fechaCreacion)}</strong>
              </div>
            </div>
          ) : (
            <p className="muted">No fue posible obtener los datos del perfil.</p>
          )}
        </section>

        <section className="security-card">
          <div className="card-heading">
            <KeyRound size={20} />
            <h2>Cambiar Contraseña</h2>
          </div>
          <p className="muted">
            Por política de seguridad financiera, al cambiar tu contraseña se revocan tus sesiones activas en el servidor.
          </p>

          <form onSubmit={handleChangePassword} className="stack-md" noValidate>
            <div className="form-group">
              <label htmlFor="new-pw">Nueva contraseña</label>
              <PasswordInput
                id="new-pw"
                value={newPassword}
                onChange={setNewPassword}
                autoComplete="new-password"
                required
              />
            </div>
            <div className="form-group">
              <label htmlFor="confirm-pw">Confirmar nueva contraseña</label>
              <PasswordInput
                id="confirm-pw"
                value={confirmPassword}
                onChange={setConfirmPassword}
                autoComplete="new-password"
                required
              />
            </div>
            <button type="submit" className="btn btn-primary" disabled={saving}>
              <ShieldCheck size={16} />
              <span>{saving ? 'Actualizando...' : 'Actualizar contraseña'}</span>
            </button>
          </form>
        </section>
      </div>
    </div>
  );
};
