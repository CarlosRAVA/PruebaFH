import React, { useEffect, useState } from 'react';
import { CheckCircle2, ShoppingBag, Tag, X } from 'lucide-react';
import { productosApi } from '../services/api';
import { CatProduct } from '../types/models';

interface ProductoDetalleModalProps {
  producto: CatProduct;
  onClose: () => void;
  onComprar: (productoActualizado: CatProduct) => void;
}

export const ProductoDetalleModal: React.FC<ProductoDetalleModalProps> = ({
  producto,
  onClose,
  onComprar,
}) => {
  const [detalle, setDetalle] = useState<CatProduct>(producto);
  const [cargando, setCargando] = useState<boolean>(true);

  useEffect(() => {
    let active = true;
    const cargar = async () => {
      try {
        const fresh = await productosApi.detalle({
          idServicio: producto.idServicio,
          idProducto: producto.idProducto || producto.id,
        });
        if (active && fresh) {
          setDetalle(fresh);
        }
      } catch {
        // Conserva la información del catálogo si falla la consulta en vivo
      } finally {
        if (active) setCargando(false);
      }
    };
    cargar();
    return () => {
      active = false;
    };
  }, [producto]);

  const esVariable = detalle.tipoFront === '2' || Number(detalle.precio) <= 0;

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="detalle-modal-title">
      <div className="modal-card">
        <div className="modal-header">
          <div>
            <span className="badge badge-info">{detalle.categoria}</span>
            <h2 id="detalle-modal-title">{detalle.nombreProducto || detalle.name}</h2>
          </div>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Cerrar detalle">
            <X size={20} />
          </button>
        </div>

        <div className="modal-body">
          {detalle.imagenUrl && (
            <div className="detail-banner-wrap">
              <img
                src={detalle.imagenUrl}
                alt={`${detalle.servicio} - ${detalle.nombreProducto || detalle.name}`}
                className="detail-banner-img"
              />
            </div>
          )}

          {cargando ? (
            <div className="inline-loading">
              <div className="spinner spinner-sm" />
              <span>Consultando información actualizada en GestoPago...</span>
            </div>
          ) : (
            <div className="confirm-box">
              <p className="summary-desc">{detalle.descripcion}</p>
              <div className="confirm-row">
                <span>Proveedor / Servicio:</span>
                <strong>{detalle.servicio} (ID {detalle.idServicio})</strong>
              </div>
              <div className="confirm-row">
                <span>Código de producto:</span>
                <code>{detalle.idProducto || detalle.id}</code>
              </div>
              <div className="confirm-row">
                <span>Disponibilidad:</span>
                <span className={`badge ${detalle.disponible ? 'badge-success' : 'badge-danger'}`}>
                  <CheckCircle2 size={14} />
                  <span>{detalle.disponible ? 'Disponible en línea' : 'No disponible'}</span>
                </span>
              </div>
              <div className="confirm-row">
                <span>Tipo de cobro:</span>
                <span>
                  <Tag size={14} style={{ verticalAlign: 'middle', marginRight: 4 }} />
                  {esVariable ? 'Monto abierto ($1.00 - $50,000.00 MXN)' : 'Precio oficial fijo'}
                </span>
              </div>
              <div className="confirm-row total">
                <span>Precio verificado:</span>
                <strong>
                  {esVariable ? 'Variable' : `$${Number(detalle.precio).toFixed(2)} MXN`}
                </strong>
              </div>
              {(detalle.leyenda || detalle.descripcion) && (
                <div className="ticket-legend-box" style={{ marginTop: '0.85rem' }}>
                  <strong>Leyenda del producto</strong>
                  <p>{detalle.leyenda || detalle.descripcion}</p>
                </div>
              )}
            </div>
          )}

          <div className="modal-actions">
            <button type="button" className="btn btn-outline" onClick={onClose}>
              Cerrar
            </button>
            <button
              type="button"
              className="btn btn-primary"
              disabled={cargando || !detalle.disponible}
              onClick={() => onComprar(detalle)}
            >
              <ShoppingBag size={16} />
              <span>Continuar a compra</span>
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
