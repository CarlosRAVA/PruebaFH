package com.proyecto.servicios.entity.sf;

import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "sesiones_usuario")
@Getter
@Setter
public class SesionUsuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "session_id", nullable = false, unique = true, length = 64)
    private String sessionId;

    @Column(nullable = false, length = 30)
    private String plataforma;

    @Column(length = 150)
    private String dispositivo;

    @Column(nullable = false)
    private Boolean activa = true;

    @CreationTimestamp
    @Column(name = "fecha_inicio", updatable = false)
    private LocalDateTime fechaInicio;

    @Column(name = "fecha_expiracion", nullable = false)
    private LocalDateTime fechaExpiracion;

    @Column(name = "fecha_cierre")
    private LocalDateTime fechaCierre;

    @Column(name = "motivo_cierre", length = 100)
    private String motivoCierre;

    public SesionUsuario() {
    }

    @Builder
    public SesionUsuario(Long id, Usuario usuario, String sessionId, String plataforma, String dispositivo,
                         Boolean activa, LocalDateTime fechaInicio, LocalDateTime fechaExpiracion,
                         LocalDateTime fechaCierre, String motivoCierre) {
        this.id = id;
        this.usuario = usuario;
        this.sessionId = sessionId;
        this.plataforma = plataforma;
        this.dispositivo = dispositivo;
        this.activa = activa != null ? activa : true;
        this.fechaInicio = fechaInicio;
        this.fechaExpiracion = fechaExpiracion;
        this.fechaCierre = fechaCierre;
        this.motivoCierre = motivoCierre;
    }
}

