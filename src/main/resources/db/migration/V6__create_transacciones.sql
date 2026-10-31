-- Migración V6: Tabla de transacciones financieras y estados de procesamiento
-- Garantiza idempotencia, registro de auditoría y soporte para conciliación con proveedores externos (Gestopago)

CREATE TABLE IF NOT EXISTS transacciones (
    id BIGSERIAL PRIMARY KEY,
    folio VARCHAR(60) NOT NULL UNIQUE,
    clave_idempotencia VARCHAR(100) NOT NULL UNIQUE,
    cuenta_id BIGINT NOT NULL,
    numero_cuenta VARCHAR(20) NOT NULL,
    id_servicio VARCHAR(50) NOT NULL,
    nombre_servicio VARCHAR(100),
    id_producto VARCHAR(50) NOT NULL,
    nombre_producto VARCHAR(150),
    referencia VARCHAR(100) NOT NULL,
    monto DECIMAL(15,2) NOT NULL,
    estatus VARCHAR(30) NOT NULL,
    codigo_respuesta_proveedor VARCHAR(20),
    mensaje_proveedor VARCHAR(255),
    num_autorizacion_proveedor VARCHAR(50),
    motivo_fallo VARCHAR(500),
    fecha_creacion TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    fecha_actualizacion TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT fk_transaccion_cuenta FOREIGN KEY (cuenta_id) REFERENCES cuentas (id)
);

CREATE INDEX IF NOT EXISTS idx_transacciones_clave_idempotencia ON transacciones(clave_idempotencia);
CREATE INDEX IF NOT EXISTS idx_transacciones_folio ON transacciones(folio);
CREATE INDEX IF NOT EXISTS idx_transacciones_numero_cuenta ON transacciones(numero_cuenta);
CREATE INDEX IF NOT EXISTS idx_transacciones_estatus ON transacciones(estatus);

