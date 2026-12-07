package com.proyecto.servicios.entity.sf;

import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "usuarios")
@Getter
@Setter
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id", nullable = true)
    private Cliente cliente;

    @Column(nullable = false, unique = true, length = 100)
    private String correo;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false, length = 30)
    private String rol = "ROLE_USER";

    @Column(nullable = false)
    private Boolean activo = true;

    @Column(name = "intentos_fallidos", nullable = false)
    private Integer intentosFallidos = 0;

    @Column(name = "bloqueado_hasta")
    private LocalDateTime bloqueadoHasta;

    @Column(name = "doble_factor_habilitado", nullable = false)
    private Boolean dobleFactorHabilitado = true;

    @Column(name = "totp_secret", length = 64)
    private String totpSecret;

    @Column(name = "totp_confirmado", nullable = false)
    private Boolean totpConfirmado = false;

    @Column(name = "ultimo_paso_totp")
    private Long ultimoPasoTotp;

    @CreationTimestamp
    @Column(name = "fecha_creacion", updatable = false)
    private LocalDateTime fechaCreacion;

    @UpdateTimestamp
    @Column(name = "fecha_actualizacion")
    private LocalDateTime fechaActualizacion;

    public Usuario() {
    }

    public Usuario(Long id, Cliente cliente, String correo, String password, String rol, Boolean activo, LocalDateTime fechaCreacion, LocalDateTime fechaActualizacion) {
        this(id, cliente, correo, password, rol, activo, 0, null, true, null, false, null, fechaCreacion, fechaActualizacion);
    }

    @Builder
    public Usuario(Long id, Cliente cliente, String correo, String password, String rol, Boolean activo,
                   Integer intentosFallidos, LocalDateTime bloqueadoHasta, Boolean dobleFactorHabilitado,
                   String totpSecret, Boolean totpConfirmado, Long ultimoPasoTotp,
                   LocalDateTime fechaCreacion, LocalDateTime fechaActualizacion) {
        this.id = id;
        this.cliente = cliente;
        this.correo = correo;
        this.password = password;
        this.rol = rol != null ? rol : "ROLE_USER";
        this.activo = activo != null ? activo : true;
        this.intentosFallidos = intentosFallidos != null ? intentosFallidos : 0;
        this.bloqueadoHasta = bloqueadoHasta;
        this.dobleFactorHabilitado = dobleFactorHabilitado != null ? dobleFactorHabilitado : true;
        this.totpSecret = totpSecret;
        this.totpConfirmado = totpConfirmado != null ? totpConfirmado : false;
        this.ultimoPasoTotp = ultimoPasoTotp;
        this.fechaCreacion = fechaCreacion;
        this.fechaActualizacion = fechaActualizacion;
    }
}
