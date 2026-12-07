package com.proyecto.servicios.service.sf;

import com.proyecto.servicios.entity.sf.Transaccion;

/**
 * Servicio encargado de generar y enviar por correo electrónico el ticket digital
 * de cada transacción, incluyendo la leyenda completa del producto adquirido.
 */
public interface TicketEmailService {

    /**
     * Envía el ticket HTML de una transacción al correo del usuario.
     * Nunca debe lanzar excepción que interrumpa una operación financiera ya autorizada.
     *
     * @return true si el ticket se envió por Webhook HTTPS o SMTP; false en modo desarrollo o si falló el envío.
     */
    boolean enviarTicketTransaccion(Transaccion transaccion, String correoDestino);
}
