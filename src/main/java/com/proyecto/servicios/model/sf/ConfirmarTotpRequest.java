package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class ConfirmarTotpRequest {

    @NotBlank(message = "El código de Google Authenticator es obligatorio")
    @Pattern(regexp = "^[0-9]{6}$", message = "El código de Google Authenticator debe contener exactamente 6 dígitos numéricos")
    private String codigoOtp;
}
