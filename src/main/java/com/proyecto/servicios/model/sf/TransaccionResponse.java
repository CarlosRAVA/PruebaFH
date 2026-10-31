package com.proyecto.servicios.model.sf;

import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.util.DataMaskingUtils;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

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
    private LocalDateTime fechaTransaccion;

    public TransaccionResponse() {
    }

    @Builder
    public TransaccionResponse(String folio, String claveIdempotencia, String numeroCuenta,
                               String idServicio, String nombreServicio, String idProducto,
                               String nombreProducto, String referencia, BigDecimal monto,
                               EstadoTransaccion estatus, String numAutorizacionProveedor,
                               String mensaje, LocalDateTime fechaTransaccion) {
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
        this.mensaje = mensaje;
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
            this.mensaje = entity.getMensajeProveedor() != null ? entity.getMensajeProveedor() : entity.getMotivoFallo();
            this.fechaTransaccion = entity.getFechaActualizacion() != null ? entity.getFechaActualizacion() : entity.getFechaCreacion();
        }
    }
}

