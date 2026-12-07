package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class Verificar2FARequest {

    @NotBlank(message = "El identificador del desafío 2FA es obligatorio")
    @Size(max = 64, message = "El identificador del desafío 2FA no puede exceder 64 caracteres")
    private String desafioId;

    @NotBlank(message = "El código OTP es obligatorio")
    @Pattern(regexp = "^[0-9]{6}$", message = "El código OTP debe contener exactamente 6 dígitos numéricos")
    private String codigoOtp;

    private Boolean forzarCierreSesionPrevia;
}

