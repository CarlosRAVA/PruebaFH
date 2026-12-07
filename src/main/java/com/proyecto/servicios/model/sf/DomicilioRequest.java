package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class DomicilioRequest {
    @NotBlank(message = "La calle es obligatoria.")
    private String calle;

    @NotBlank(message = "El número exterior es obligatorio.")
    private String numeroExterior;

    private String numeroInterior;

    @NotBlank(message = "La colonia es obligatoria.")
    private String colonia;

    @NotBlank(message = "El municipio es obligatorio.")
    private String municipio;

    @NotNull(message = "El estado es obligatorio.")
    private Long estadoId;

    @NotBlank(message = "El código postal es obligatorio.")
    @Pattern(regexp = "^\\d{5}$", message = "El código postal debe tener exactamente 5 dígitos.")
    private String codigoPostal;
}
