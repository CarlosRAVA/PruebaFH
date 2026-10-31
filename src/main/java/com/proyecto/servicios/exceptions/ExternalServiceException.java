package com.proyecto.servicios.exceptions;

/**
 * Excepción lanzada cuando ocurre una falla técnica, rechazo HTTP inesperado o error de integración
 * con un servicio externo (como Gestopago).
 */
public class ExternalServiceException extends RuntimeException {

    private final Object data;

    public ExternalServiceException(String message) {
        super(message);
        this.data = null;
    }

    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
        this.data = null;
    }

    public ExternalServiceException(String message, Object data) {
        super(message);
        this.data = data;
    }

    public Object getData() {
        return data;
    }
}

