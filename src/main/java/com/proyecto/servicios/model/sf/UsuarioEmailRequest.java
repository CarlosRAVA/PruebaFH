package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Data;

@Data
public class UsuarioEmailRequest {

    @NotBlank(message = "El correo electrónico es obligatorio")
    @Email(message = "El formato del correo electrónico es inválido")
    private String correo;

    public UsuarioEmailRequest() {
    }

    @Builder
    public UsuarioEmailRequest(String correo) {
        this.correo = correo;
    }
}

