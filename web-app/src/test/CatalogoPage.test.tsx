import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { CatalogoPage } from '../pages/CatalogoPage';
import { ToastProvider } from '../context/ToastContext';
import { CartProvider } from '../context/CartContext';
import { productosApi } from '../services/api';

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    session: { correo: 'carlos@empresa.com', rol: 'ROLE_USER', plataforma: 'WEB', sessionId: 's1' },
    cuentas: [],
    refreshCuentas: vi.fn(),
  }),
}));

describe('CatalogoPage - Imágenes, filtros y detalle de productos', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('renderiza imágenes de productos, categorías y abre modal de detalle', async () => {
    const producto = {
      id: '5896',
      name: 'Cinepolis 3D - IMAX',
      status: 'ACTIVE',
      idServicio: '151',
      servicio: 'Cinepolis',
      idProducto: '5896',
      nombreProducto: 'Cinepolis 3D - IMAX',
      descripcion: '1 boleto de cine 3D IMAX',
      precio: 105,
      categoria: 'Entretenimiento',
      tipoFront: '1',
      imagenUrl: 'data:image/svg+xml;base64,PHN2Zy8+',
      disponible: true,
    };

    vi.spyOn(productosApi, 'catalogo').mockResolvedValue({
      productos: [producto],
      categoriasDisponibles: ['Entretenimiento', 'Pago de Servicios'],
      paginaActual: 0,
      tamanoPagina: 12,
      totalElementos: 1,
      totalPaginas: 1,
      tieneSiguiente: false,
      tieneAnterior: false,
    });
    vi.spyOn(productosApi, 'detalle').mockResolvedValue(producto);

    render(
      <ToastProvider>
        <CartProvider>
          <CatalogoPage />
        </CartProvider>
      </ToastProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('Cinepolis 3D - IMAX')).toBeInTheDocument();
    });

    const img = screen.getByRole('img', { name: /Cinepolis - Cinepolis 3D - IMAX/i });
    expect(img).toHaveAttribute('src', 'data:image/svg+xml;base64,PHN2Zy8+');

    fireEvent.click(screen.getByRole('button', { name: /Ver detalle de Cinepolis 3D - IMAX/i }));

    await waitFor(() => {
      expect(screen.getByText(/Precio verificado:/i)).toBeInTheDocument();
      expect(screen.getByRole('button', { name: /Continuar a compra/i })).toBeInTheDocument();
    });
  });
});
