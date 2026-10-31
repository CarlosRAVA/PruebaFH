package com.proyecto.servicios.exceptions;

/**
 * Excepción lanzada cuando la comunicación con un proveedor externo (como Gestopago)
 * supera el tiempo de espera (timeout) o se interrumpe la conexión de red.
 *
 * REGLA FINANCIERA CRÍTICA:
 * Un timeout NO significa que la transacción no se haya procesado en el proveedor.
 * La transacción debe mantenerse en estado EN_CONCILIACION y el saldo en reserva preventiva
 * hasta que un proceso de consulta o conciliación determine el resultado real.
 */
public class ExternalServiceTimeoutException extends RuntimeException {

    private final Object data;

    public ExternalServiceTimeoutException(String message) {
        super(message);
        this.data = null;
    }

    public ExternalServiceTimeoutException(String message, Object data) {
        super(message);
        this.data = data;
    }

    public Object getData() {
        return data;
    }
}

