package com.proyecto.servicios.model.sf;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UsuarioSearchRequest {

    private String correo;
    private String nombre;
    private Boolean activo;
    private String rol;
    private LocalDateTime fechaInicio;
    private LocalDateTime fechaFin;

    public UsuarioSearchRequest() {
    }

    @Builder
    public UsuarioSearchRequest(String correo, String nombre, Boolean activo, String rol, LocalDateTime fechaInicio, LocalDateTime fechaFin) {
        this.correo = correo;
        this.nombre = nombre;
        this.activo = activo;
        this.rol = rol;
        this.fechaInicio = fechaInicio;
        this.fechaFin = fechaFin;
    }
}
