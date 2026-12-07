import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { RoleRoute } from '../components/RoleRoute';

let mockRol = 'ROLE_USER';

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    isAuthenticated: true,
    isInitializing: false,
    session: { correo: 'u@empresa.com', rol: mockRol, plataforma: 'WEB', sessionId: 's1' },
  }),
}));

describe('RoleRoute - Control de acceso por rol', () => {
  it('bloquea acceso a /admin para ROLE_USER redirigiendo a /dashboard', () => {
    mockRol = 'ROLE_USER';
    render(
      <MemoryRouter initialEntries={['/admin']}>
        <Routes>
          <Route path="/dashboard" element={<div>Dashboard Cliente</div>} />
          <Route
            path="/admin"
            element={
              <RoleRoute requiredRole="ROLE_ADMIN">
                <div>Panel Admin</div>
              </RoleRoute>
            }
          />
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByText('Dashboard Cliente')).toBeInTheDocument();
    expect(screen.queryByText('Panel Admin')).not.toBeInTheDocument();
  });

  it('permite acceso a /admin para ROLE_ADMIN', () => {
    mockRol = 'ROLE_ADMIN';
    render(
      <MemoryRouter initialEntries={['/admin']}>
        <Routes>
          <Route path="/dashboard" element={<div>Dashboard Cliente</div>} />
          <Route
            path="/admin"
            element={
              <RoleRoute requiredRole="ROLE_ADMIN">
                <div>Panel Admin</div>
              </RoleRoute>
            }
          />
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByText('Panel Admin')).toBeInTheDocument();
  });
});
