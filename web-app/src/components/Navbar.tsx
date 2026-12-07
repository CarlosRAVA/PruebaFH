import React, { useState } from 'react';
import { NavLink, useNavigate } from 'react-router-dom';
import {
  CreditCard,
  History,
  LayoutDashboard,
  LogOut,
  Menu,
  Shield,
  ShieldCheck,
  ShoppingBag,
  ShoppingCart,
  User,
  Wallet,
  X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { ThemeToggleButton } from './ThemeToggleButton';

export const Navbar: React.FC = () => {
  const { session, cuentas, logout } = useAuth();
  const { totalCount } = useCart();
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);

  const cuentaPrincipal =
    cuentas.find((c) => c.estatus.toUpperCase() === 'ACTIVA') || cuentas[0];
  const isAdmin = session?.rol === 'ROLE_ADMIN';

  const handleLogout = async () => {
    await logout('Cierre manual desde barra de navegación');
    navigate('/login', { replace: true });
  };

  return (
    <header className="navbar">
      <div className="navbar-inner">
        <div className="navbar-brand" onClick={() => navigate('/dashboard')}>
          <div className="brand-icon">GP</div>
          <div>
            <span className="brand-title">GestoPago Digital</span>
            <span className="brand-badge">WEB</span>
          </div>
        </div>

        <button
          className="mobile-menu-btn"
          type="button"
          aria-label="Alternar menú"
          onClick={() => setMenuOpen((prev) => !prev)}
        >
          {menuOpen ? <X size={22} /> : <Menu size={22} />}
        </button>

        <nav className={`navbar-links ${menuOpen ? 'open' : ''}`}>
          <NavLink
            to="/dashboard"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            onClick={() => setMenuOpen(false)}
          >
            <LayoutDashboard size={17} />
            <span>Inicio</span>
          </NavLink>
          <NavLink
            to="/catalogo"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            onClick={() => setMenuOpen(false)}
          >
            <ShoppingBag size={17} />
            <span>Catálogo</span>
          </NavLink>
          <NavLink
            to="/carrito"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            onClick={() => setMenuOpen(false)}
          >
            <ShoppingCart size={17} />
            <span>Carrito</span>
            {totalCount > 0 && <span className="cart-count-pill">{totalCount}</span>}
          </NavLink>
          <NavLink
            to="/cuentas"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            onClick={() => setMenuOpen(false)}
          >
            <CreditCard size={17} />
            <span>Cuentas</span>
          </NavLink>
          <NavLink
            to="/historial"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            onClick={() => setMenuOpen(false)}
          >
            <History size={17} />
            <span>Historial</span>
          </NavLink>
          <NavLink
            to="/seguridad"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            onClick={() => setMenuOpen(false)}
          >
            <ShieldCheck size={17} />
            <span>2FA</span>
          </NavLink>
          <NavLink
            to="/perfil"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            onClick={() => setMenuOpen(false)}
          >
            <User size={17} />
            <span>Perfil</span>
          </NavLink>
          {isAdmin && (
            <NavLink
              to="/admin"
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
              onClick={() => setMenuOpen(false)}
            >
              <Shield size={17} />
              <span>Admin</span>
            </NavLink>
          )}
        </nav>

        <div className={`navbar-user ${menuOpen ? 'open' : ''}`}>
          {cuentaPrincipal && (
            <div className="balance-pill" title={`Cuenta ${cuentaPrincipal.numeroCuenta}`}>
              <Wallet size={15} />
              <span>
                ${Number(cuentaPrincipal.saldo).toLocaleString('es-MX', { minimumFractionDigits: 2 })} MXN
              </span>
            </div>
          )}
          <ThemeToggleButton />
          <button type="button" className="btn btn-outline btn-sm" onClick={handleLogout}>
            <LogOut size={15} />
            <span>Salir</span>
          </button>
        </div>
      </div>
    </header>
  );
};
