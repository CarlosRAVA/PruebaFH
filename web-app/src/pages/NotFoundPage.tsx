import React from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, Compass } from 'lucide-react';

export const NotFoundPage: React.FC = () => (
  <div className="auth-layout">
    <div className="auth-card" style={{ textAlign: 'center' }}>
      <Compass size={44} style={{ margin: '0 auto', color: 'var(--primary)' }} />
      <h1>404 — Ruta no encontrada</h1>
      <p className="muted">La vista solicitada no existe en GestoPago Digital.</p>
      <Link to="/dashboard" className="btn btn-primary full-width">
        <ArrowLeft size={16} />
        <span>Volver al inicio</span>
      </Link>
    </div>
  </div>
);
