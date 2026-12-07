import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { ThemeProvider } from './context/ThemeContext';
import { ToastProvider } from './context/ToastContext';
import { AuthProvider } from './context/AuthContext';
import { CartProvider } from './context/CartContext';
import { ProtectedRoute } from './components/ProtectedRoute';
import { RoleRoute } from './components/RoleRoute';
import { Navbar } from './components/Navbar';
import { LoginPage } from './pages/LoginPage';
import { RegisterPage } from './pages/RegisterPage';
import { DashboardPage } from './pages/DashboardPage';
import { CatalogoPage } from './pages/CatalogoPage';
import { CheckoutPage } from './pages/CheckoutPage';
import { CuentasPage } from './pages/CuentasPage';
import { HistorialPage } from './pages/HistorialPage';
import { PerfilPage } from './pages/PerfilPage';
import { SeguridadPage } from './pages/SeguridadPage';
import { AdminPage } from './pages/AdminPage';
import { NotFoundPage } from './pages/NotFoundPage';

const AppShell: React.FC<{ children: React.ReactNode }> = ({ children }) => (
  <div className="app-shell">
    <Navbar />
    <main className="app-main">{children}</main>
  </div>
);

export const App: React.FC = () => {
  return (
    <ThemeProvider>
      <ToastProvider>
        <AuthProvider>
          <CartProvider>
            <BrowserRouter>
              <Routes>
                <Route path="/login" element={<LoginPage />} />
                <Route path="/registro" element={<RegisterPage />} />
                <Route path="/" element={<Navigate to="/dashboard" replace />} />
                <Route
                  path="/dashboard"
                  element={
                    <ProtectedRoute>
                      <AppShell>
                        <DashboardPage />
                      </AppShell>
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/catalogo"
                  element={
                    <ProtectedRoute>
                      <AppShell>
                        <CatalogoPage />
                      </AppShell>
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/carrito"
                  element={
                    <ProtectedRoute>
                      <AppShell>
                        <CheckoutPage />
                      </AppShell>
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/cuentas"
                  element={
                    <ProtectedRoute>
                      <AppShell>
                        <CuentasPage />
                      </AppShell>
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/historial"
                  element={
                    <ProtectedRoute>
                      <AppShell>
                        <HistorialPage />
                      </AppShell>
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/perfil"
                  element={
                    <ProtectedRoute>
                      <AppShell>
                        <PerfilPage />
                      </AppShell>
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/seguridad"
                  element={
                    <ProtectedRoute>
                      <AppShell>
                        <SeguridadPage />
                      </AppShell>
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/admin"
                  element={
                    <RoleRoute requiredRole="ROLE_ADMIN">
                      <AppShell>
                        <AdminPage />
                      </AppShell>
                    </RoleRoute>
                  }
                />
                <Route path="*" element={<NotFoundPage />} />
              </Routes>
            </BrowserRouter>
          </CartProvider>
        </AuthProvider>
      </ToastProvider>
    </ThemeProvider>
  );
};

export default App;
