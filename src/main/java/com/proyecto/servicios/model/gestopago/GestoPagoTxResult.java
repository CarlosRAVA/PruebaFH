package com.proyecto.servicios.model.gestopago;

import lombok.Builder;
import lombok.Getter;

@Getter
public class GestoPagoTxResult {

    private final boolean exitoso;
    private final String numAutorizacion;
    private final String codigoMensaje;
    private final String mensaje;

    @Builder
    public GestoPagoTxResult(boolean exitoso, String numAutorizacion, String codigoMensaje, String mensaje) {
        this.exitoso = exitoso;
        this.numAutorizacion = numAutorizacion;
        this.codigoMensaje = codigoMensaje;
        this.mensaje = mensaje;
    }

    public static GestoPagoTxResult exitoso(String numAutorizacion, String codigoMensaje, String mensaje) {
        return GestoPagoTxResult.builder()
                .exitoso(true)
                .numAutorizacion(numAutorizacion)
                .codigoMensaje(codigoMensaje)
                .mensaje(mensaje)
                .build();
    }

    public static GestoPagoTxResult fallido(String codigoMensaje, String mensaje) {
        return GestoPagoTxResult.builder()
                .exitoso(false)
                .numAutorizacion(null)
                .codigoMensaje(codigoMensaje)
                .mensaje(mensaje)
                .build();
    }
}

