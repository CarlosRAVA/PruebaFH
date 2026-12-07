import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { CompraModal } from '../components/CompraModal';
import { ApiError, productosApi, transaccionesApi } from '../services/api';
import { CatProduct, TransaccionResponse } from '../types/models';

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    session: {
      correo: 'carlos@empresa.com',
      rol: 'ROLE_USER',
      plataforma: 'WEB',
      sessionId: 'sess-1',
      numeroCuenta: '1234567890',
    },
    cuentas: [
      {
        id: 1,
        clienteId: 5,
        numeroCuenta: '1234567890',
        saldo: 1000,
        estatus: 'ACTIVA',
        fechaCreacion: '2026-11-28T10:00:00',
      },
    ],
    refreshCuentas: vi.fn().mockResolvedValue(undefined),
  }),
}));

const productoPrueba: CatProduct = {
  id: '14302',
  name: 'ABIB 100',
  status: 'ACTIVE',
  idServicio: '2284',
  servicio: 'ABIB',
  idProducto: '14302',
  nombreProducto: 'ABIB 100',
  descripcion: 'Recarga ABIB $100.00 MXN',
  precio: 100,
  categoria: 'Recargas y Telefonía',
  tipoFront: '1',
  disponible: true,
};

describe('CompraModal - Anti-doble clic y manejo de timeout 504', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.spyOn(productosApi, 'detalle').mockResolvedValue(productoPrueba);
  });

  it('impide cobro duplicado ante doble clic rápido en Confirmar y pagar', async () => {
    let resolvePago!: (value: TransaccionResponse) => void;
    const pagarSpy = vi.spyOn(transaccionesApi, 'pagar').mockImplementation(
      () =>
        new Promise<TransaccionResponse>((resolve) => {
          resolvePago = resolve;
        })
    );

    render(<CompraModal producto={productoPrueba} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Revisar compra' })).not.toBeDisabled();
    });

    fireEvent.change(screen.getByLabelText(/Número de teléfono/i), { target: { value: '4181234567' } });
    fireEvent.click(screen.getByRole('button', { name: 'Revisar compra' }));

    const btnConfirmar = screen.getByRole('button', { name: 'Confirmar y pagar' });
    fireEvent.click(btnConfirmar);
    fireEvent.click(btnConfirmar);
    fireEvent.click(btnConfirmar);

    expect(pagarSpy).toHaveBeenCalledTimes(1);

    resolvePago({
      folio: 'TX-WEB-001',
      claveIdempotencia: 'WEB-1',
      numeroCuenta: '******7890',
      idServicio: '2284',
      nombreServicio: 'ABIB',
      idProducto: '14302',
      nombreProducto: 'ABIB 100',
      referencia: '******4567',
      monto: 100,
      estatus: 'EXITOSA',
      numAutorizacionProveedor: 'AUT-111',
      fechaTransaccion: '2026-11-28T12:00:00',
    });

    await waitFor(() => {
      expect(screen.getByText('Compra Exitosa')).toBeInTheDocument();
      expect(screen.getByText('TX-WEB-001')).toBeInTheDocument();
    });
  });

  it('en timeout 504 muestra estado Pendiente/Conciliación y permite consultar estado real sin recobrar', async () => {
    vi.spyOn(transaccionesApi, 'pagar').mockRejectedValueOnce(
      new ApiError('Tiempo de espera agotado con GestoPago.', 504, {
        folio: 'TX-TIMEOUT-88',
        estatus: 'EN_CONCILIACION',
      })
    );

    const consultarSpy = vi.spyOn(transaccionesApi, 'consultar').mockResolvedValueOnce({
      folio: 'TX-TIMEOUT-88',
      claveIdempotencia: 'WEB-T',
      numeroCuenta: '******7890',
      idServicio: '2284',
      nombreServicio: 'ABIB',
      idProducto: '14302',
      nombreProducto: 'ABIB 100',
      referencia: '******4567',
      monto: 100,
      estatus: 'CONCILIADA_EXITOSA',
      numAutorizacionProveedor: 'AUT-CONC-1',
      fechaTransaccion: '2026-11-28T12:05:00',
    });

    render(<CompraModal producto={productoPrueba} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Revisar compra' })).not.toBeDisabled();
    });

    fireEvent.change(screen.getByLabelText(/Número de teléfono/i), { target: { value: '4181234567' } });
    fireEvent.click(screen.getByRole('button', { name: 'Revisar compra' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirmar y pagar' }));

    await waitFor(() => {
      expect(screen.getByText(/Operación Pendiente \/ En Conciliación/i)).toBeInTheDocument();
      expect(screen.getByText('TX-TIMEOUT-88')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Verificar estado real/i }));

    await waitFor(() => {
      expect(consultarSpy).toHaveBeenCalledTimes(1);
      expect(screen.getByText('Compra Exitosa')).toBeInTheDocument();
    });
  });

  it('bloquea el cierre del modal mientras el pago está en curso para evitar doble cobro', async () => {
    let resolvePago!: (value: TransaccionResponse) => void;
    vi.spyOn(transaccionesApi, 'pagar').mockImplementation(
      () =>
        new Promise<TransaccionResponse>((resolve) => {
          resolvePago = resolve;
        })
    );

    const onCloseMock = vi.fn();
    render(<CompraModal producto={productoPrueba} onClose={onCloseMock} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Revisar compra' })).not.toBeDisabled();
    });

    fireEvent.change(screen.getByLabelText(/Número de teléfono/i), { target: { value: '4181234567' } });
    fireEvent.click(screen.getByRole('button', { name: 'Revisar compra' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirmar y pagar' }));

    const btnCerrar = screen.getByRole('button', { name: 'Cerrar' });
    expect(btnCerrar).toBeDisabled();
    fireEvent.click(btnCerrar);
    expect(onCloseMock).not.toHaveBeenCalled();

    resolvePago({
      folio: 'TX-LOCK-1',
      claveIdempotencia: 'WEB-LOCK',
      numeroCuenta: '******7890',
      idServicio: '2284',
      nombreServicio: 'ABIB',
      idProducto: '14302',
      nombreProducto: 'ABIB 100',
      referencia: '******4567',
      monto: 100,
      estatus: 'EXITOSA',
      fechaTransaccion: '2026-11-28T13:00:00',
    });

    await waitFor(() => {
      expect(screen.getByText('Compra Exitosa')).toBeInTheDocument();
    });
  });

  it('en error de red donde el servidor confirma 404 (no registrada) permite reintentar con nueva clave', async () => {
    vi.spyOn(transaccionesApi, 'pagar').mockRejectedValueOnce(
      new ApiError('No fue posible conectar con el servidor.', 0)
    );
    vi.spyOn(transaccionesApi, 'consultar').mockRejectedValueOnce(
      new ApiError('No se encontró ninguna transacción.', 404)
    );

    render(<CompraModal producto={productoPrueba} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Revisar compra' })).not.toBeDisabled();
    });

    fireEvent.change(screen.getByLabelText(/Número de teléfono/i), { target: { value: '4181234567' } });
    fireEvent.click(screen.getByRole('button', { name: 'Revisar compra' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirmar y pagar' }));

    await waitFor(() => {
      expect(screen.getByText('Interrupción de Comunicación')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Consultar si se procesó/i }));

    await waitFor(() => {
      expect(screen.getByText('Operación No Registrada en Servidor')).toBeInTheDocument();
      expect(screen.getByRole('button', { name: /Reintentar con nueva clave/i })).toBeInTheDocument();
    });
  });

  it('muestra Número de referencia (CFE) para luz/agua y rechaza LADA inválida en recargas', async () => {
    const cfeProducto: CatProduct = {
      id: '1001',
      name: 'CFE Pago de Luz',
      status: 'ACTIVE',
      idServicio: '100',
      servicio: 'CFE',
      idProducto: '1001',
      nombreProducto: 'CFE Pago de Luz',
      descripcion: 'Pago de servicio CFE',
      precio: 0,
      categoria: 'Pago de Servicios',
      tipoFront: '2',
      disponible: true,
    };

    vi.spyOn(productosApi, 'detalle').mockResolvedValueOnce(cfeProducto);
    const { unmount } = render(<CompraModal producto={cfeProducto} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByLabelText('Número de referencia (CFE)')).toBeInTheDocument();
    });
    expect(screen.queryByLabelText(/Número de teléfono/i)).not.toBeInTheDocument();
    unmount();

    // Ahora probar LADA inválida en recarga
    vi.spyOn(productosApi, 'detalle').mockResolvedValueOnce(productoPrueba);
    render(<CompraModal producto={productoPrueba} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Revisar compra' })).not.toBeDisabled();
    });
    fireEvent.change(screen.getByLabelText('Número de teléfono (10 dígitos)'), { target: { value: '1991234567' } });
    fireEvent.click(screen.getByRole('button', { name: 'Revisar compra' }));

    await waitFor(() => {
      expect(screen.getAllByText(/LADA válida de México/i).length).toBeGreaterThanOrEqual(1);
    });
  });

  it('muestra la leyenda del producto y permite reenviar el ticket al correo tras compra exitosa', async () => {
    vi.spyOn(transaccionesApi, 'pagar').mockResolvedValueOnce({
      folio: 'TX-TICKET-WEB',
      claveIdempotencia: 'WEB-TK-1',
      numeroCuenta: '******7890',
      idServicio: '2284',
      nombreServicio: 'ABIB',
      idProducto: '14302',
      nombreProducto: 'ABIB 100',
      referencia: '******4567',
      monto: 100,
      estatus: 'EXITOSA',
      numAutorizacionProveedor: 'AUT-TK-1',
      leyendaProducto: 'Soporte 24h marcando al *787. Conserva tu comprobante ABIB.',
      correoTicket: 'ca***@empresa.com',
      ticketEnviadoCorreo: true,
      fechaTransaccion: '2026-12-07T12:00:00',
    });

    const reenviarSpy = vi.spyOn(transaccionesApi, 'reenviarTicket').mockResolvedValueOnce({
      folio: 'TX-TICKET-WEB',
      claveIdempotencia: 'WEB-TK-1',
      numeroCuenta: '******7890',
      idServicio: '2284',
      nombreServicio: 'ABIB',
      idProducto: '14302',
      nombreProducto: 'ABIB 100',
      referencia: '******4567',
      monto: 100,
      estatus: 'EXITOSA',
      leyendaProducto: 'Soporte 24h marcando al *787. Conserva tu comprobante ABIB.',
      correoTicket: 'ca***@empresa.com',
      ticketEnviadoCorreo: true,
      fechaTransaccion: '2026-12-07T12:00:00',
    });

    render(<CompraModal producto={productoPrueba} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Revisar compra' })).not.toBeDisabled();
    });

    fireEvent.change(screen.getByLabelText(/Número de teléfono/i), { target: { value: '4181234567' } });
    fireEvent.click(screen.getByRole('button', { name: 'Revisar compra' }));
    fireEvent.click(screen.getByRole('button', { name: 'Confirmar y pagar' }));

    await waitFor(() => {
      expect(screen.getByText('Compra Exitosa')).toBeInTheDocument();
      expect(screen.getAllByText('Leyenda del producto').length).toBeGreaterThanOrEqual(1);
      expect(screen.getByText('Soporte 24h marcando al *787. Conserva tu comprobante ABIB.')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Reenviar al correo/i }));
    await waitFor(() => {
      expect(reenviarSpy).toHaveBeenCalledWith({ folio: 'TX-TICKET-WEB' });
    });
  });

  it('muestra advertencias en español cuando faltan campos obligatorios al enviar el formulario', async () => {
    render(<CompraModal producto={productoPrueba} onClose={vi.fn()} onSuccess={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Revisar compra' })).not.toBeDisabled();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Revisar compra' }));

    await waitFor(() => {
      expect(screen.getAllByText('El número de teléfono es obligatorio (10 dígitos).').length).toBeGreaterThanOrEqual(1);
    });
  });
});
