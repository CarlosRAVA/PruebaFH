package com.proyecto.servicios.entity.sf;

import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "codigos_2fa")
@Getter
@Setter
public class Codigo2FA {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "desafio_id", nullable = false, unique = true, length = 64)
    private String desafioId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "codigo_hash", nullable = false)
    private String codigoHash;

    @Column(name = "canal", nullable = false, length = 30)
    private String canal = "TOTP";

    @Column(nullable = false, length = 30)
    private String plataforma;

    @Column(length = 150)
    private String dispositivo;

    @Column(name = "intentos_fallidos", nullable = false)
    private Integer intentosFallidos = 0;

    @Column(nullable = false)
    private Boolean usado = false;

    @Column(nullable = false)
    private Boolean bloqueado = false;

    @Column(name = "forzar_cierre_sesion_previa", nullable = false)
    private Boolean forzarCierreSesionPrevia = false;

    @CreationTimestamp
    @Column(name = "fecha_creacion", updatable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "fecha_expiracion", nullable = false)
    private LocalDateTime fechaExpiracion;

    @Column(name = "fecha_uso")
    private LocalDateTime fechaUso;

    public Codigo2FA() {
    }

    @Builder
    public Codigo2FA(Long id, String desafioId, Usuario usuario, String codigoHash, String canal, String plataforma,
            String dispositivo, Integer intentosFallidos, Boolean usado, Boolean bloqueado,
            Boolean forzarCierreSesionPrevia, LocalDateTime fechaCreacion,
            LocalDateTime fechaExpiracion, LocalDateTime fechaUso) {
        this.id = id;
        this.desafioId = desafioId;
        this.usuario = usuario;
        this.codigoHash = codigoHash;
        this.canal = (canal != null && !canal.isBlank()) ? canal : "TOTP";
        this.plataforma = plataforma;
        this.dispositivo = dispositivo;
        this.intentosFallidos = intentosFallidos != null ? intentosFallidos : 0;
        this.usado = usado != null ? usado : false;
        this.bloqueado = bloqueado != null ? bloqueado : false;
        this.forzarCierreSesionPrevia = forzarCierreSesionPrevia != null ? forzarCierreSesionPrevia : false;
        this.fechaCreacion = fechaCreacion;
        this.fechaExpiracion = fechaExpiracion;
        this.fechaUso = fechaUso;
    }
}
