package com.proyecto.servicios.entity.sf;

import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "transacciones")
@Getter
@Setter
public class Transaccion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String folio;

    @Column(name = "clave_idempotencia", nullable = false, unique = true, length = 100)
    private String claveIdempotencia;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cuenta_id", nullable = false)
    private Cuenta cuenta;

    @Column(name = "numero_cuenta", nullable = false, length = 20)
    private String numeroCuenta;

    @Column(name = "id_servicio", nullable = false, length = 50)
    private String idServicio;

    @Column(name = "nombre_servicio", length = 100)
    private String nombreServicio;

    @Column(name = "id_producto", nullable = false, length = 50)
    private String idProducto;

    @Column(name = "nombre_producto", length = 150)
    private String nombreProducto;

    @Column(nullable = false, length = 100)
    private String referencia;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal monto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoTransaccion estatus;

    @Column(name = "codigo_respuesta_proveedor", length = 20)
    private String codigoRespuestaProveedor;

    @Column(name = "mensaje_proveedor", length = 255)
    private String mensajeProveedor;

    @Column(name = "num_autorizacion_proveedor", length = 50)
    private String numAutorizacionProveedor;

    @Column(name = "motivo_fallo", length = 500)
    private String motivoFallo;

    @Column(name = "leyenda_producto", columnDefinition = "TEXT")
    private String leyendaProducto;

    @Column(name = "correo_ticket", length = 150)
    private String correoTicket;

    @Column(name = "ticket_enviado_correo", nullable = false)
    private Boolean ticketEnviadoCorreo = Boolean.FALSE;

    @Column(name = "fecha_envio_ticket")
    private LocalDateTime fechaEnvioTicket;

    @CreationTimestamp
    @Column(name = "fecha_creacion", updatable = false)
    private LocalDateTime fechaCreacion;

    @UpdateTimestamp
    @Column(name = "fecha_actualizacion")
    private LocalDateTime fechaActualizacion;

    public Transaccion() {
    }

    @Builder
    public Transaccion(Long id, String folio, String claveIdempotencia, Cuenta cuenta, String numeroCuenta,
                       String idServicio, String nombreServicio, String idProducto, String nombreProducto,
                       String referencia, BigDecimal monto, EstadoTransaccion estatus,
                       String codigoRespuestaProveedor, String mensajeProveedor, String numAutorizacionProveedor,
                       String motivoFallo, String leyendaProducto, String correoTicket,
                       Boolean ticketEnviadoCorreo, LocalDateTime fechaEnvioTicket,
                       LocalDateTime fechaCreacion, LocalDateTime fechaActualizacion) {
        this.id = id;
        this.folio = folio;
        this.claveIdempotencia = claveIdempotencia;
        this.cuenta = cuenta;
        this.numeroCuenta = numeroCuenta;
        this.idServicio = idServicio;
        this.nombreServicio = nombreServicio;
        this.idProducto = idProducto;
        this.nombreProducto = nombreProducto;
        this.referencia = referencia;
        this.monto = monto;
        this.estatus = estatus;
        this.codigoRespuestaProveedor = codigoRespuestaProveedor;
        this.mensajeProveedor = mensajeProveedor;
        this.numAutorizacionProveedor = numAutorizacionProveedor;
        this.motivoFallo = motivoFallo;
        this.leyendaProducto = leyendaProducto;
        this.correoTicket = correoTicket;
        this.ticketEnviadoCorreo = ticketEnviadoCorreo != null ? ticketEnviadoCorreo : Boolean.FALSE;
        this.fechaEnvioTicket = fechaEnvioTicket;
        this.fechaCreacion = fechaCreacion;
        this.fechaActualizacion = fechaActualizacion;
    }
}

