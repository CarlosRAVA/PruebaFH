package com.proyecto.servicios.entity.sf;

/**
 * Estados del ciclo de vida de una transacción financiera.
 * Modela la máquina de estados para operaciones financieras con terceros (Gestopago),
 * soportando idempotencia, reservas, fallos definitivos con reversa y estados de conciliación por timeout.
 */
public enum EstadoTransaccion {
    /**
     * Solicitud recibida y parámetros validados contra catálogo y saldo.
     */
    INICIADA,

    /**
     * Saldo descontado de la cuenta de forma atómica bajo bloqueo pesimista.
     * En espera de respuesta del proveedor externo.
     */
    PROCESANDO,

    /**
     * Operación confirmada exitosamente por Gestopago con número de autorización.
     */
    EXITOSA,

    /**
     * Operación rechazada de forma confirmada por el proveedor (carrier no responde, fondos insuficientes en carrier, etc.).
     * El saldo ha sido reembolsado atómicamente a la cuenta del cliente.
     */
    FALLIDA,

    /**
     * Ocurrió un tiempo de espera (timeout) o interrupción de comunicación durante la llamada al proveedor.
     * El saldo permanece en reserva preventiva. No se reembolsa hasta que se concilie con el proveedor.
     */
    EN_CONCILIACION,

    /**
     * Transacción en conciliación que fue confirmada como exitosa por el proveedor tras consulta posterior.
     */
    CONCILIADA_EXITOSA,

    /**
     * Transacción en conciliación que fue confirmada como rechazada por el proveedor tras consulta posterior.
     * El saldo fue reembolsado al cliente.
     */
    CONCILIADA_REEMBOLSADA
}

