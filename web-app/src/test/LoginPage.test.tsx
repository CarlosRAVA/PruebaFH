import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { LoginPage } from '../pages/LoginPage';
import { ToastProvider } from '../context/ToastContext';
import { ApiError, authApi, clientesApi } from '../services/api';

const establishSessionMock = vi.fn();

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    isAuthenticated: false,
    establishSession: establishSessionMock,
    sessionAlert: null,
    clearSessionAlert: vi.fn(),
  }),
}));

describe('LoginPage - Sesión única (409) y Google Authenticator 2FA', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    establishSessionMock.mockReset();
  });

  it('detecta conflicto 409 de sesión previa, permite forzar cierre y muestra QR 2FA', async () => {
    const loginSpy = vi
      .spyOn(authApi, 'login')
      .mockRejectedValueOnce(
        new ApiError('Ya existe una sesión activa en la plataforma FLUTTER.', 409, {
          sessionId: 'sess-flutter-1',
          correo: 'carlos@empresa.com',
          plataforma: 'FLUTTER',
          dispositivo: 'Pixel 8',
          activa: true,
          fechaInicio: '2026-11-28T10:00:00',
          fechaExpiracion: '2026-11-28T11:00:00',
        })
      )
      .mockResolvedValueOnce({
        requiere2fa: true,
        desafioId: 'des-2fa-99',
        metodo2fa: 'TOTP',
        requiereConfigurarTotp: true,
        totpSecret: 'JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP',
        otpAuthUrl: 'otpauth://totp/GestoPago:carlos@empresa.com?secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP',
        codigosRecuperacionGenerados: ['AAAA1111', 'BBBB2222'],
        plataforma: 'WEB',
        correo: 'carlos@empresa.com',
      });

    const verifySpy = vi.spyOn(authApi, 'verificar2FA').mockResolvedValueOnce({
      token: 'jwt-web-ok',
      tipoToken: 'Bearer',
      expiraEn: 3600000,
      requiere2fa: false,
      sessionId: 'sess-web-2',
      plataforma: 'WEB',
      correo: 'carlos@empresa.com',
      rol: 'ROLE_USER',
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <LoginPage />
        </MemoryRouter>
      </ToastProvider>
    );

    fireEvent.change(screen.getByLabelText('Correo electrónico'), { target: { value: 'carlos@empresa.com' } });
    fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: 'Password123!' } });
    fireEvent.click(screen.getByRole('button', { name: /Google Authenticator/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));

    await waitFor(() => {
      expect(screen.getByText(/Sesión activa detectada en FLUTTER/i)).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Cerrar sesión anterior e ingresar aquí/i }));

    await waitFor(() => {
      expect(screen.getByText(/Verificación en dos pasos con Google Authenticator/i)).toBeInTheDocument();
      expect(screen.getByText('JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP')).toBeInTheDocument();
    });

    expect(loginSpy).toHaveBeenNthCalledWith(
      2,
      expect.objectContaining({ forzarCierreSesionPrevia: true, plataforma: 'WEB' })
    );

    fireEvent.change(screen.getByLabelText(/Código de 6 dígitos/i), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: /Verificar e iniciar sesión/i }));

    await waitFor(() => {
      expect(verifySpy).toHaveBeenCalledWith({
        desafioId: 'des-2fa-99',
        codigoOtp: '123456',
        forzarCierreSesionPrevia: false,
      });
      expect(establishSessionMock).toHaveBeenCalled();
    });
  });

  it('exige contraseña actual en la pantalla de recuperación 2FA', async () => {
    render(
      <ToastProvider>
        <MemoryRouter>
          <LoginPage />
        </MemoryRouter>
      </ToastProvider>
    );

    fireEvent.click(screen.getByRole('button', { name: /Usar código de respaldo/i }));

    expect(screen.getByLabelText('Contraseña actual')).toBeInTheDocument();
    expect(screen.getByLabelText(/Código de recuperación/i)).toBeInTheDocument();
  });

  it('permite iniciar sesión solicitando código OTP de 6 dígitos al correo electrónico', async () => {
    const loginSpy = vi.spyOn(authApi, 'login').mockResolvedValueOnce({
      requiere2fa: true,
      desafioId: 'des-mail-1',
      metodo2fa: 'EMAIL_OTP',
      requiereConfigurarTotp: false,
      plataforma: 'WEB',
      correo: 'carlos@empresa.com',
    });

    const verifySpy = vi.spyOn(authApi, 'verificar2FA').mockResolvedValueOnce({
      token: 'jwt-mail-ok',
      tipoToken: 'Bearer',
      expiraEn: 3600000,
      requiere2fa: false,
      sessionId: 'sess-mail-1',
      plataforma: 'WEB',
      correo: 'carlos@empresa.com',
      rol: 'ROLE_USER',
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <LoginPage />
        </MemoryRouter>
      </ToastProvider>
    );

    fireEvent.change(screen.getByLabelText('Correo electrónico'), { target: { value: 'carlos@empresa.com' } });
    fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: 'Password123!' } });
    fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));

    await waitFor(() => {
      expect(screen.getByText(/Código OTP de 6 dígitos enviado a tu correo/i)).toBeInTheDocument();
    });

    expect(loginSpy).toHaveBeenCalledWith(
      expect.objectContaining({ metodo2fa: 'EMAIL_OTP', plataforma: 'WEB' })
    );

    fireEvent.change(screen.getByLabelText(/Código de 6 dígitos/i), { target: { value: '654321' } });
    fireEvent.click(screen.getByRole('button', { name: /Verificar e iniciar sesión/i }));

    await waitFor(() => {
      expect(verifySpy).toHaveBeenCalledWith({
        desafioId: 'des-mail-1',
        codigoOtp: '654321',
        forzarCierreSesionPrevia: false,
      });
      expect(establishSessionMock).toHaveBeenCalled();
    });
  });

  it('muestra por defecto solo Iniciar sesión y permite seleccionar la pestaña Crear cuenta con validación estricta', async () => {
    const registrarSpy = vi.spyOn(clientesApi, 'registrar').mockResolvedValueOnce({
      id: 99,
      nombre: 'Ana',
      apellidoPaterno: 'López',
      apellidoMaterno: 'Pérez',
      correoElectronico: 'ana.nuevo@empresa.com',
      activo: true,
    });

    render(
      <ToastProvider>
        <MemoryRouter>
          <LoginPage />
        </MemoryRouter>
      </ToastProvider>
    );

    // Al abrir la app NO se muestra inmediatamente el formulario de registro
    expect(screen.queryByLabelText('CURP (18 caracteres) *')).not.toBeInTheDocument();

    // El botón de ojo alterna visibilidad de la contraseña correctamente
    const loginPwInput = screen.getByLabelText('Contraseña') as HTMLInputElement;
    expect(loginPwInput.type).toBe('password');
    fireEvent.click(screen.getAllByRole('button', { name: 'Mostrar contraseña' })[0]);
    expect(loginPwInput.type).toBe('text');
    fireEvent.click(screen.getAllByRole('button', { name: 'Ocultar contraseña' })[0]);
    expect(loginPwInput.type).toBe('password');

    // Seleccionar la pestaña "Crear cuenta"
    fireEvent.click(screen.getByRole('tab', { name: /Crear cuenta/i }));

    // Ahora sí aparece el formulario con todas las reglas y validación progresiva al escribir
    const curpInput = screen.getByLabelText('CURP (18 caracteres) *');
    expect(curpInput).toBeInTheDocument();
    fireEvent.change(curpInput, { target: { value: 'INVALIDA' } });
    expect(screen.getByText(/Formato de CURP inválido/i)).toBeInTheDocument();

    // Intentar enviar con CURP inválida y contraseña sin símbolo (@#$%^&+=!)
    fireEvent.change(screen.getByLabelText('Nombre *'), { target: { value: 'Ana' } });
    fireEvent.change(screen.getByLabelText('Apellido paterno *'), { target: { value: 'López' } });
    fireEvent.change(screen.getByLabelText('Apellido materno *'), { target: { value: 'Pérez' } });
    fireEvent.change(screen.getByLabelText('Fecha de nacimiento (18+) *'), { target: { value: '2015-05-10' } });
    fireEvent.change(screen.getByLabelText('RFC con homoclave *'), { target: { value: 'MALO' } });
    fireEvent.change(screen.getByLabelText('Contraseña segura *'), { target: { value: 'Password123' } });
    fireEvent.click(screen.getByRole('button', { name: /Registrar nuevo usuario/i }));

    await waitFor(() => {
      expect(screen.getByText(/Debes ser mayor de 18 años/i)).toBeInTheDocument();
      expect(screen.getByText(/Formato de CURP inválido/i)).toBeInTheDocument();
      expect(screen.getByText(/Mínimo 8 caracteres con mayúscula/i)).toBeInTheDocument();
    });
    expect(registrarSpy).not.toHaveBeenCalled();

    // Corregir todos los campos conforme a las reglas del backend
    fireEvent.change(screen.getByLabelText('Fecha de nacimiento (18+) *'), { target: { value: '1998-05-15' } });
    fireEvent.change(screen.getByLabelText('CURP (18 caracteres) *'), { target: { value: 'LOPA980515MGTZRR01' } });
    fireEvent.change(screen.getByLabelText('RFC con homoclave *'), { target: { value: 'LOPA980515AB1' } });
    fireEvent.change(screen.getByLabelText('Teléfono móvil (10 dígitos) *'), { target: { value: '4181234567' } });
    fireEvent.change(screen.getByLabelText('Ocupación *'), { target: { value: 'Ingeniera' } });
    fireEvent.change(screen.getByLabelText('Empresa / Institución *'), { target: { value: 'UTNG' } });
    fireEvent.change(screen.getByLabelText('Ingreso mensual (MXN) *'), { target: { value: '18000' } });
    fireEvent.change(screen.getByLabelText('Código postal (5 dígitos) *'), { target: { value: '37800' } });
    fireEvent.change(screen.getByLabelText('Calle *'), { target: { value: 'Hidalgo' } });
    fireEvent.change(screen.getByLabelText('Número exterior *'), { target: { value: '120' } });
    fireEvent.change(screen.getByLabelText('Colonia *'), { target: { value: 'Centro' } });
    fireEvent.change(screen.getByLabelText('Municipio *'), { target: { value: 'Dolores Hidalgo' } });
    fireEvent.change(screen.getByLabelText('Correo electrónico *'), { target: { value: 'Ana.Nuevo@Empresa.com' } });
    fireEvent.change(screen.getByLabelText('Contraseña segura *'), { target: { value: 'Segura123!' } });
    fireEvent.change(screen.getByLabelText('Confirmar contraseña *'), { target: { value: 'Segura123!' } });

    fireEvent.click(screen.getByRole('button', { name: /Registrar nuevo usuario/i }));

    await waitFor(() => {
      expect(registrarSpy).toHaveBeenCalledWith(
        expect.objectContaining({
          curp: 'LOPA980515MGTZRR01',
          rfc: 'LOPA980515AB1',
          correoElectronico: 'ana.nuevo@empresa.com',
          telefonoMovil: 4181234567,
          paisNacionalidadId: 1,
        })
      );
    });
  });
});
