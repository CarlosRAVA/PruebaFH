package com.proyecto.servicios.service.sf;

/**
 * Servicio para el envío de códigos OTP de 6 dígitos por correo electrónico en el flujo 2FA.
 */
public interface EmailOtpService {

    /**
     * Envía un código OTP de 6 dígitos al correo del usuario autenticado.
     *
     * @return true si el correo fue despachado por SMTP; false si no hay SMTP configurado en desarrollo.
     */
    boolean enviarCodigoOtp(String correoDestino, String codigoOtp, String plataforma, int minutosVigencia);
}
