package com.proyecto.servicios.util;

/**
 * Utilidad de seguridad para enmascaramiento de información sensible (PII, tokens y credenciales).
 * Previene la fuga de secretos en respuestas HTTP, trazas de excepción y archivos de log.
 */
public final class DataMaskingUtils {

    private DataMaskingUtils() {
    }

    /**
     * Enmascara un token Bearer o clave de autenticación.
     * Ejemplo: "qmzAAEYF...Kw==" -> "qmzA...****"
     */
    public static String maskToken(String token) {
        if (token == null || token.isBlank()) {
            return "[NO_CONFIGURADO]";
        }
        String limpio = token.trim();
        if (limpio.length() <= 8) {
            return "********";
        }
        return limpio.substring(0, 4) + "...****";
    }

    /**
     * Enmascara un número de cuenta dejando visibles únicamente los últimos 4 dígitos.
     * Ejemplo: "9876543210" -> "******3210"
     */
    public static String maskNumeroCuenta(String numeroCuenta) {
        if (numeroCuenta == null || numeroCuenta.isBlank()) {
            return "[VACÍO]";
        }
        String limpio = numeroCuenta.trim();
        if (limpio.length() <= 4) {
            return "****";
        }
        return "******" + limpio.substring(limpio.length() - 4);
    }

    /**
     * Enmascara una referencia o número de servicio/teléfono.
     * Ejemplo: "4181234567" -> "******4567"
     */
    public static String maskReferencia(String referencia) {
        if (referencia == null || referencia.isBlank()) {
            return "[VACÍO]";
        }
        String limpio = referencia.trim();
        if (limpio.length() <= 4) {
            return "****";
        }
        return "******" + limpio.substring(limpio.length() - 4);
    }

    /**
     * Enmascara un correo electrónico para protección de identidad.
     * Ejemplo: "carlos@empresa.com" -> "c***s@empresa.com"
     */
    public static String maskCorreo(String correo) {
        if (correo == null || !correo.contains("@")) {
            return "[PROTEGIDO]";
        }
        String[] partes = correo.split("@", 2);
        String usuario = partes[0];
        String dominio = partes[1];
        if (usuario.length() <= 2) {
            return "*@" + dominio;
        }
        return usuario.charAt(0) + "***" + usuario.charAt(usuario.length() - 1) + "@" + dominio;
    }
}

