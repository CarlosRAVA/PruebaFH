import React, { useCallback, useEffect, useState } from 'react';
import {
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock,
  CreditCard,
  Eye,
  Film,
  Layers,
  Package,
  RefreshCw,
  Search,
  ShoppingBag,
  ShoppingCart,
  Smartphone,
  Zap,
} from 'lucide-react';
import { ApiError, productosApi, transaccionesApi } from '../services/api';
import {
  clearPendingPayment,
  getPendingPayment,
  PendingPaymentRecord,
} from '../services/pendingPayment';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { useToast } from '../context/ToastContext';
import { CatalogoPaginadoResponse, CatProduct } from '../types/models';
import { CompraModal } from '../components/CompraModal';
import { ProductoDetalleModal } from '../components/ProductoDetalleModal';

function iconoPorCategoria(categoria: string) {
  const norm = categoria.toLowerCase();
  if (norm.includes('entretenimiento')) return <Film size={20} />;
  if (norm.includes('recargas') || norm.includes('telefonía')) return <Smartphone size={20} />;
  if (norm.includes('pago')) return <Zap size={20} />;
  return <CreditCard size={20} />;
}

export const CatalogoPage: React.FC = () => {
  const { refreshCuentas } = useAuth();
  const { addItem, hasItem } = useCart();
  const { showToast } = useToast();
  const [catalogo, setCatalogo] = useState<CatalogoPaginadoResponse | null>(null);
  const [page, setPage] = useState<number>(0);
  const [categoria, setCategoria] = useState<string>('');
  const [busquedaInput, setBusquedaInput] = useState<string>('');
  const [busquedaAplicada, setBusquedaAplicada] = useState<string>('');
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [productoDetalle, setProductoDetalle] = useState<CatProduct | null>(null);
  const [productoCompra, setProductoCompra] = useState<CatProduct | null>(null);
  const [pendingTx, setPendingTx] = useState<PendingPaymentRecord | null>(() => getPendingPayment());
  const [verificandoPending, setVerificandoPending] = useState<boolean>(false);

  const sincronizarPending = useCallback(() => {
    setPendingTx(getPendingPayment());
  }, []);

  const verificarPendingTx = async () => {
    if (!pendingTx || verificandoPending) return;
    setVerificandoPending(true);
    try {
      const res = await transaccionesApi.consultar({
        folio: pendingTx.folio || undefined,
        claveIdempotencia: pendingTx.claveIdempotencia,
      });
      if (res.estatus === 'EXITOSA' || res.estatus === 'CONCILIADA_EXITOSA') {
        clearPendingPayment();
        sincronizarPending();
        await refreshCuentas();
        showToast(`Operación ${res.folio} confirmada como EXITOSA.`, 'success');
      } else if (res.estatus === 'FALLIDA' || res.estatus === 'CONCILIADA_REEMBOLSADA') {
        clearPendingPayment();
        sincronizarPending();
        await refreshCuentas();
        showToast(`Operación ${res.folio} finalizó en ${res.estatus}. Tu saldo fue reembolsado.`, 'info');
      } else {
        showToast(`La operación ${res.folio} sigue en estatus ${res.estatus}.`, 'info');
      }
    } catch (err) {
      if (err instanceof ApiError && err.status === 404) {
        clearPendingPayment();
        sincronizarPending();
        showToast('Confirmado: esa operación no se registró en el servidor y tu saldo no fue afectado.', 'info');
      } else if (err instanceof ApiError) {
        showToast(err.message, 'error');
      }
    } finally {
      setVerificandoPending(false);
    }
  };

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setPage(0);
      setBusquedaAplicada(busquedaInput.trim());
    }, 350);
    return () => window.clearTimeout(timer);
  }, [busquedaInput]);

  const cargarCatalogo = useCallback(
    async (forzarActualizacion = false) => {
      setIsLoading(true);
      setErrorMsg(null);
      try {
        const res = await productosApi.catalogo({
          page,
          size: 12,
          categoria: categoria || undefined,
          busqueda: busquedaAplicada || undefined,
          forzarActualizacion,
        });
        setCatalogo(res);
        if (forzarActualizacion) {
          showToast('Catálogo sincronizado con GestoPago.', 'success');
        }
      } catch (err) {
        if (err instanceof ApiError) {
          setErrorMsg(err.message);
        } else {
          setErrorMsg('No fue posible cargar el catálogo de productos.');
        }
      } finally {
        setIsLoading(false);
      }
    },
    [page, categoria, busquedaAplicada, showToast]
  );

  useEffect(() => {
    cargarCatalogo(false);
  }, [cargarCatalogo]);

  const categorias = catalogo?.categoriasDisponibles || [];

  return (
    <div className="page-container">
      <div className="page-header">
        <div>
          <h1>Catálogo de Productos GestoPago</h1>
          <p>Recargas electrónicas, entretenimiento y pago de servicios en tiempo real</p>
        </div>
        <button
          type="button"
          className="btn btn-outline"
          disabled={isLoading}
          onClick={() => cargarCatalogo(true)}
        >
          <RefreshCw size={16} className={isLoading ? 'spin-icon' : ''} />
          <span>Actualizar catálogo</span>
        </button>
      </div>

      {pendingTx && (
        <div className="alert alert-warning" role="status" style={{ justifyContent: 'space-between', marginBottom: '1rem', flexWrap: 'wrap' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
            <Clock size={18} />
            <span>
              Operación pendiente de verificación: <strong>{pendingTx.productoNombre}</strong> (${Number(pendingTx.monto).toFixed(2)} MXN)
              {pendingTx.folio ? ` — Folio ${pendingTx.folio}` : ''}
            </span>
          </div>
          <button
            type="button"
            className="btn btn-warning btn-sm"
            disabled={verificandoPending}
            onClick={verificarPendingTx}
          >
            <RefreshCw size={15} className={verificandoPending ? 'spin-icon' : ''} />
            <span>{verificandoPending ? 'Verificando...' : 'Verificar estado ahora'}</span>
          </button>
        </div>
      )}

      {catalogo && !isLoading && (
        <div className="kpi-strip">
          <div className="kpi-card">
            <Package size={18} />
            <div>
              <span className="kpi-label">Productos disponibles</span>
              <strong>{catalogo.totalElementos}</strong>
            </div>
          </div>
          <div className="kpi-card">
            <Layers size={18} />
            <div>
              <span className="kpi-label">Categorías activas</span>
              <strong>{categorias.length}</strong>
            </div>
          </div>
          <div className="kpi-card">
            <CheckCircle2 size={18} />
            <div>
              <span className="kpi-label">Sincronización</span>
              <strong>En línea (GestoPago REST)</strong>
            </div>
          </div>
        </div>
      )}

      <div className="filters-bar">
        <div className="search-box">
          <Search size={18} />
          <input
            type="text"
            aria-label="Buscar productos"
            value={busquedaInput}
            onChange={(e) => setBusquedaInput(e.target.value)}
            placeholder="Buscar producto, servicio o descripción..."
          />
        </div>

        <div className="category-pills" role="tablist" aria-label="Categorías de productos">
          <button
            type="button"
            className={`pill ${categoria === '' ? 'active' : ''}`}
            onClick={() => {
              setPage(0);
              setCategoria('');
            }}
          >
            Todas
          </button>
          {categorias.map((cat) => (
            <button
              key={cat}
              type="button"
              className={`pill ${categoria === cat ? 'active' : ''}`}
              onClick={() => {
                setPage(0);
                setCategoria(cat);
              }}
            >
              {cat}
            </button>
          ))}
        </div>
      </div>

      {errorMsg && (
        <div className="error-panel" role="alert">
          <p>{errorMsg}</p>
          <button type="button" className="btn btn-primary btn-sm" onClick={() => cargarCatalogo(false)}>
            Reintentar
          </button>
        </div>
      )}

      {isLoading ? (
        <div className="products-grid" aria-busy="true" aria-label="Cargando productos">
          {Array.from({ length: 6 }).map((_, idx) => (
            <div key={idx} className="product-card skeleton-card">
              <div className="skeleton skeleton-banner" />
              <div className="skeleton skeleton-line sm" />
              <div className="skeleton skeleton-line lg" />
              <div className="skeleton skeleton-line md" />
              <div className="skeleton-footer">
                <div className="skeleton skeleton-pill" />
                <div className="skeleton skeleton-btn" />
              </div>
            </div>
          ))}
        </div>
      ) : !catalogo || catalogo.productos.length === 0 ? (
        <div className="empty-panel">
          <p>No se encontraron productos que coincidan con tu búsqueda.</p>
          {(categoria || busquedaInput) && (
            <button
              type="button"
              className="btn btn-outline btn-sm"
              onClick={() => {
                setCategoria('');
                setBusquedaInput('');
                setPage(0);
              }}
            >
              Limpiar filtros
            </button>
          )}
        </div>
      ) : (
        <>
          <div className="products-grid">
            {catalogo.productos.map((prod) => {
              const esVariable = prod.tipoFront === '2' || Number(prod.precio) <= 0;
              return (
                <article key={`${prod.idServicio}-${prod.idProducto || prod.id}`} className="product-card">
                  {prod.imagenUrl ? (
                    <div className="product-media">
                      <img
                        src={prod.imagenUrl}
                        alt={`${prod.servicio} - ${prod.nombreProducto || prod.name}`}
                        className="product-img"
                        loading="lazy"
                      />
                      <span className={`availability-dot ${prod.disponible ? 'available' : 'unavailable'}`}>
                        {prod.disponible ? 'Disponible' : 'Agotado'}
                      </span>
                    </div>
                  ) : (
                    <div className="product-card-top">
                      <div className="product-icon">{iconoPorCategoria(prod.categoria || '')}</div>
                      <span className="badge badge-info">{prod.categoria}</span>
                    </div>
                  )}

                  <div className="product-card-body">
                    <div className="product-meta-row">
                      <span className="product-service">{prod.servicio}</span>
                      <span className="badge badge-info">{prod.categoria}</span>
                    </div>
                    <h3>{prod.nombreProducto || prod.name}</h3>
                    <p>{prod.descripcion}</p>
                  </div>

                  <div className="product-card-footer">
                    <div className="product-price">
                      {esVariable ? (
                        <span className="price-variable">Monto abierto</span>
                      ) : (
                        <strong>${Number(prod.precio).toFixed(2)} MXN</strong>
                      )}
                    </div>
                    <div className="product-card-actions">
                      <button
                        type="button"
                        className="btn btn-outline btn-sm"
                        aria-label={`Ver detalle de ${prod.nombreProducto || prod.name}`}
                        onClick={() => setProductoDetalle(prod)}
                      >
                        <Eye size={15} />
                        <span>Detalle</span>
                      </button>
                      <button
                        type="button"
                        className="btn btn-outline btn-sm btn-icon-only"
                        disabled={!prod.disponible}
                        aria-label={`Agregar ${prod.nombreProducto || prod.name} al carrito`}
                        title={hasItem(prod.idProducto || prod.id) ? 'Ya está en el carrito' : 'Agregar al carrito'}
                        onClick={() => {
                          const agregado = addItem(prod);
                          showToast(
                            agregado
                              ? `${prod.nombreProducto || prod.name} agregado al carrito.`
                              : `${prod.nombreProducto || prod.name} ya está en tu carrito.`,
                            agregado ? 'success' : 'info'
                          );
                        }}
                      >
                        <ShoppingCart size={15} />
                      </button>
                      <button
                        type="button"
                        className="btn btn-primary btn-sm btn-buy"
                        disabled={!prod.disponible}
                        onClick={() => setProductoCompra(prod)}
                      >
                        <ShoppingBag size={15} />
                        <span>{prod.disponible ? 'Comprar' : 'No disponible'}</span>
                      </button>
                    </div>
                  </div>
                </article>
              );
            })}
          </div>

          <div className="pagination-bar">
            <button
              type="button"
              className="btn btn-outline btn-sm"
              disabled={!catalogo.tieneAnterior}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
            >
              <ChevronLeft size={16} />
              <span>Anterior</span>
            </button>
            <span className="pagination-info">
              Página {catalogo.paginaActual + 1} de {Math.max(1, catalogo.totalPaginas)} ({catalogo.totalElementos} productos)
            </span>
            <button
              type="button"
              className="btn btn-outline btn-sm"
              disabled={!catalogo.tieneSiguiente}
              onClick={() => setPage((p) => p + 1)}
            >
              <span>Siguiente</span>
              <ChevronRight size={16} />
            </button>
          </div>
        </>
      )}

      {productoDetalle && (
        <ProductoDetalleModal
          producto={productoDetalle}
          onClose={() => setProductoDetalle(null)}
          onComprar={(actualizado) => {
            setProductoDetalle(null);
            setProductoCompra(actualizado);
          }}
        />
      )}

      {productoCompra && (
        <CompraModal
          producto={productoCompra}
          onClose={() => setProductoCompra(null)}
          onPendingChange={sincronizarPending}
          onSuccess={() => {
            showToast('Compra procesada y registrada en tu historial.', 'success');
          }}
        />
      )}
    </div>
  );
};
