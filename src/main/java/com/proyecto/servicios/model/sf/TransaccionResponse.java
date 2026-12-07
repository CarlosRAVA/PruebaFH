package com.proyecto.servicios.model.sf;

import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.util.DataMaskingUtils;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * DTO de respuesta para operaciones financieras.
 * NO expone entidades JPA y enmascara datos sensibles como número de cuenta y referencia.
 */
@Data
public class TransaccionResponse {

    private String folio;
    private String claveIdempotencia;
    private String numeroCuenta;
    private String idServicio;
    private String nombreServicio;
    private String idProducto;
    private String nombreProducto;
    private String referencia;
    private BigDecimal monto;
    private EstadoTransaccion estatus;
    private String numAutorizacionProveedor;
    private String mensaje;
    private String leyendaProducto;
    private String correoTicket;
    private Boolean ticketEnviadoCorreo;
    private LocalDateTime fechaEnvioTicket;
    private LocalDateTime fechaTransaccion;

    public TransaccionResponse() {
    }

    @Builder
    public TransaccionResponse(String folio, String claveIdempotencia, String numeroCuenta,
                               String idServicio, String nombreServicio, String idProducto,
                               String nombreProducto, String referencia, BigDecimal monto,
                               EstadoTransaccion estatus, String numAutorizacionProveedor,
                               String mensaje, String leyendaProducto, String correoTicket,
                               Boolean ticketEnviadoCorreo, LocalDateTime fechaEnvioTicket,
                               LocalDateTime fechaTransaccion) {
        this.folio = folio;
        this.claveIdempotencia = claveIdempotencia;
        this.numeroCuenta = DataMaskingUtils.maskNumeroCuenta(numeroCuenta);
        this.idServicio = idServicio;
        this.nombreServicio = nombreServicio;
        this.idProducto = idProducto;
        this.nombreProducto = nombreProducto;
        this.referencia = DataMaskingUtils.maskReferencia(referencia);
        this.monto = monto;
        this.estatus = estatus;
        this.numAutorizacionProveedor = numAutorizacionProveedor;
        this.mensaje = sanitizarMensaje(mensaje);
        this.leyendaProducto = leyendaProducto;
        this.correoTicket = correoTicket != null ? DataMaskingUtils.maskCorreo(correoTicket) : null;
        this.ticketEnviadoCorreo = ticketEnviadoCorreo;
        this.fechaEnvioTicket = fechaEnvioTicket;
        this.fechaTransaccion = fechaTransaccion;
    }

    public TransaccionResponse(Transaccion entity) {
        if (entity != null) {
            this.folio = entity.getFolio();
            this.claveIdempotencia = entity.getClaveIdempotencia();
            this.numeroCuenta = DataMaskingUtils.maskNumeroCuenta(entity.getNumeroCuenta());
            this.idServicio = entity.getIdServicio();
            this.nombreServicio = entity.getNombreServicio();
            this.idProducto = entity.getIdProducto();
            this.nombreProducto = entity.getNombreProducto();
            this.referencia = DataMaskingUtils.maskReferencia(entity.getReferencia());
            this.monto = entity.getMonto();
            this.estatus = entity.getEstatus();
            this.numAutorizacionProveedor = entity.getNumAutorizacionProveedor();
            this.mensaje = sanitizarMensaje(entity.getMensajeProveedor() != null ? entity.getMensajeProveedor() : entity.getMotivoFallo());
            this.leyendaProducto = entity.getLeyendaProducto();
            this.correoTicket = entity.getCorreoTicket() != null ? DataMaskingUtils.maskCorreo(entity.getCorreoTicket()) : null;
            this.ticketEnviadoCorreo = entity.getTicketEnviadoCorreo();
            this.fechaEnvioTicket = entity.getFechaEnvioTicket();
            this.fechaTransaccion = entity.getFechaActualizacion() != null ? entity.getFechaActualizacion() : entity.getFechaCreacion();
        }
    }

    private static String sanitizarMensaje(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("simulada en modo pruebas") || lower.contains("sin cobro real en proveedor externo")) {
            return null;
        }
        return raw;
    }
}

