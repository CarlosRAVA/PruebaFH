package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CuentaRequest {
    @NotNull(message = "El identificador del cliente es obligatorio.")
    private Long clienteId;
}
