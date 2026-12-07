import React from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

interface RoleRouteProps {
  requiredRole: string;
  children: React.ReactNode;
}

export const RoleRoute: React.FC<RoleRouteProps> = ({ requiredRole, children }) => {
  const { session, isAuthenticated, isInitializing } = useAuth();

  if (isInitializing) {
    return (
      <div className="fullpage-center">
        <div className="spinner" />
        <p>Verificando permisos...</p>
      </div>
    );
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }

  if (!session || session.rol.toUpperCase() !== requiredRole.toUpperCase()) {
    return <Navigate to="/dashboard" replace />;
  }

  return <>{children}</>;
};
