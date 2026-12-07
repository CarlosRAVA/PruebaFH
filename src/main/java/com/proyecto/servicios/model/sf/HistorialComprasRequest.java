package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class HistorialComprasRequest {

    @Min(value = 0, message = "El número de página no puede ser negativo")
    private Integer page = 0;

    @Min(value = 1, message = "El tamaño de página debe ser al menos 1")
    @Max(value = 100, message = "El tamaño de página no debe exceder 100")
    private Integer size = 10;

    @Size(max = 20, message = "El número de cuenta no debe exceder 20 caracteres")
    private String numeroCuenta;

    @Size(max = 100, message = "El filtro de búsqueda no debe exceder 100 caracteres")
    private String busqueda;
}

