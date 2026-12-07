package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CerrarSesionRequest {

    @Size(max = 64, message = "El identificador de sesión no puede exceder 64 caracteres")
    private String sessionId;

    @Size(max = 100, message = "El motivo no puede exceder 100 caracteres")
    private String motivo;
}

