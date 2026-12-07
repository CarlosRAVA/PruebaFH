package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AuthRequest {

    @NotBlank(message = "El correo electrónico es obligatorio")
    @Email(message = "El formato del correo electrónico es inválido")
    @Size(max = 100, message = "El correo electrónico no puede exceder 100 caracteres")
    private String correo;

    @NotBlank(message = "La contraseña es obligatoria")
    private String password;

    @Size(max = 30, message = "La plataforma no puede exceder 30 caracteres")
    private String plataforma;

    @Size(max = 150, message = "El dispositivo no puede exceder 150 caracteres")
    private String dispositivo;

    @Size(max = 30, message = "El método 2FA no puede exceder 30 caracteres")
    private String metodo2fa;

    private Boolean forzarCierreSesionPrevia;
}
