package com.proyecto.servicios.model.gestopago;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

@XmlRootElement(name = "AUTORIZACION")
@XmlAccessorType(XmlAccessType.FIELD)
public class GestoPagoTxXmlResponse {

    @XmlElement(name = "NUM_AUTORIZACION")
    private String numAutorizacion;

    @XmlElement(name = "CODIGO_MENSAJE")
    private String codigoMensaje;

    @XmlElement(name = "MENSAJE")
    private String mensaje;

    public GestoPagoTxXmlResponse() {
    }

    public GestoPagoTxXmlResponse(String numAutorizacion, String codigoMensaje, String mensaje) {
        this.numAutorizacion = numAutorizacion;
        this.codigoMensaje = codigoMensaje;
        this.mensaje = mensaje;
    }

    public String getNumAutorizacion() {
        return numAutorizacion != null ? numAutorizacion.trim() : null;
    }

    public void setNumAutorizacion(String numAutorizacion) {
        this.numAutorizacion = numAutorizacion;
    }

    public String getCodigoMensaje() {
        return codigoMensaje != null ? codigoMensaje.trim() : null;
    }

    public void setCodigoMensaje(String codigoMensaje) {
        this.codigoMensaje = codigoMensaje;
    }

    public String getMensaje() {
        return mensaje != null ? mensaje.trim() : null;
    }

    public void setMensaje(String mensaje) {
        this.mensaje = mensaje;
    }

    /**
     * Determina si la transacción fue aprobada por el proveedor Gestopago.
     * En Gestopago, NUM_AUTORIZACION diferente de -1 y código 00/01 representa éxito.
     */
    public boolean isExitoso() {
        if (numAutorizacion == null || "-1".equals(numAutorizacion.trim())) {
            return false;
        }
        return "00".equals(codigoMensaje) || "01".equals(codigoMensaje);
    }
}

