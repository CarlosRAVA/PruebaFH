package com.proyecto.servicios.model.sf;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SesionActivaResponse {

    private String sessionId;
    private String correo;
    private String plataforma;
    private String dispositivo;
    private Boolean activa;
    private LocalDateTime fechaInicio;
    private LocalDateTime fechaExpiracion;

    public SesionActivaResponse() {
    }

    @Builder
    public SesionActivaResponse(String sessionId, String correo, String plataforma, String dispositivo,
                                Boolean activa, LocalDateTime fechaInicio, LocalDateTime fechaExpiracion) {
        this.sessionId = sessionId;
        this.correo = correo;
        this.plataforma = plataforma;
        this.dispositivo = dispositivo;
        this.activa = activa;
        this.fechaInicio = fechaInicio;
        this.fechaExpiracion = fechaExpiracion;
    }
}

