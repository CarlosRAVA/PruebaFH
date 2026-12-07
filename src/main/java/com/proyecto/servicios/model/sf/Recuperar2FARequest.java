package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class Recuperar2FARequest {

    @NotBlank(message = "El correo electrónico es obligatorio")
    @Email(message = "El formato del correo electrónico es inválido")
    @Size(max = 100, message = "El correo electrónico no puede exceder 100 caracteres")
    private String correo;

    @NotBlank(message = "La contraseña actual es obligatoria para recuperar el acceso 2FA")
    private String password;

    @NotBlank(message = "El código de recuperación es obligatorio")
    @Size(min = 6, max = 20, message = "El código de recuperación debe tener entre 6 y 20 caracteres")
    private String codigoRecuperacion;

    @Size(max = 30, message = "La plataforma no puede exceder 30 caracteres")
    private String plataforma;

    @Size(max = 150, message = "El dispositivo no puede exceder 150 caracteres")
    private String dispositivo;

    private Boolean forzarCierreSesionPrevia;
}

