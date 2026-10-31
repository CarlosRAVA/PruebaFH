package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Data;

@Data
public class UsuarioStatusRequest {

    private Long id;

    @NotBlank(message = "El correo electrónico del usuario es obligatorio")
    @Email(message = "El formato del correo electrónico es inválido")
    private String correo;

    @NotNull(message = "El estado activo es obligatorio (true o false)")
    private Boolean activo;

    public UsuarioStatusRequest() {
    }

    @Builder
    public UsuarioStatusRequest(Long id, String correo, Boolean activo) {
        this.id = id;
        this.correo = correo;
        this.activo = activo;
    }
}
