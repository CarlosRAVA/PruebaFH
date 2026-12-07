package com.proyecto.servicios.exceptions;

/**
 * Excepción lanzada cuando ocurre una falla técnica, rechazo HTTP inesperado o error de integración
 * con un servicio externo (como Gestopago).
 */
public class ExternalServiceException extends RuntimeException {

    private final Object data;
    private final boolean requiereConciliacion;

    public ExternalServiceException(String message) {
        super(message);
        this.data = null;
        this.requiereConciliacion = true;
    }

    public ExternalServiceException(String message, boolean requiereConciliacion) {
        super(message);
        this.data = null;
        this.requiereConciliacion = requiereConciliacion;
    }

    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
        this.data = null;
        this.requiereConciliacion = true;
    }

    public ExternalServiceException(String message, Object data) {
        super(message);
        this.data = data;
        this.requiereConciliacion = true;
    }

    public ExternalServiceException(String message, Object data, boolean requiereConciliacion) {
        super(message);
        this.data = data;
        this.requiereConciliacion = requiereConciliacion;
    }

    public Object getData() {
        return data;
    }

    public boolean isRequiereConciliacion() {
        return requiereConciliacion;
    }
}
