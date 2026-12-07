import React from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { RegisterForm } from '../components/RegisterForm';
import { ThemeToggleButton } from '../components/ThemeToggleButton';

export const RegisterPage: React.FC = () => {
  const navigate = useNavigate();

  return (
    <div className="auth-layout">
      <div className="auth-theme-float">
        <ThemeToggleButton />
      </div>

      <div className="auth-card auth-card-wide">
        <div className="auth-header">
          <div className="brand-icon lg">GP</div>
          <h1>Crear cuenta GestoPago</h1>
          <p>Registro completo con cuenta activa ($1,000.00 MXN iniciales) y verificación en dos pasos</p>
        </div>

        <RegisterForm
          onSuccess={() => {
            window.setTimeout(() => navigate('/login'), 1200);
          }}
        />

        <div className="auth-footer-links">
          <Link to="/login" className="btn-link">
            <ArrowLeft size={14} style={{ verticalAlign: 'middle', marginRight: 4 }} />
            Ya tengo cuenta, iniciar sesión
          </Link>
        </div>
      </div>
    </div>
  );
};
