package com.proyecto.servicios.entity.sf;

import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "codigos_recuperacion_2fa")
@Getter
@Setter
public class CodigoRecuperacion2FA {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "codigo_hash", nullable = false)
    private String codigoHash;

    @Column(nullable = false)
    private Boolean usado = false;

    @CreationTimestamp
    @Column(name = "fecha_creacion", updatable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "fecha_uso")
    private LocalDateTime fechaUso;

    public CodigoRecuperacion2FA() {
    }

    @Builder
    public CodigoRecuperacion2FA(Long id, Usuario usuario, String codigoHash, Boolean usado,
                                 LocalDateTime fechaCreacion, LocalDateTime fechaUso) {
        this.id = id;
        this.usuario = usuario;
        this.codigoHash = codigoHash;
        this.usado = usado != null ? usado : false;
        this.fechaCreacion = fechaCreacion;
        this.fechaUso = fechaUso;
    }
}

