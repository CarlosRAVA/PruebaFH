package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Data;

@Data
public class ClienteEmailRequest {

    @NotBlank(message = "El correo electrónico es obligatorio")
    @Email(message = "El formato del correo electrónico es inválido")
    private String correoElectronico;

    public ClienteEmailRequest() {
    }

    @Builder
    public ClienteEmailRequest(String correoElectronico) {
        this.correoElectronico = correoElectronico;
    }
}

