package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ProductoCatalogoRequest {

    @Min(value = 0, message = "El número de página no puede ser negativo")
    private Integer page = 0;

    @Min(value = 1, message = "El tamaño de página debe ser al menos 1")
    @Max(value = 100, message = "El tamaño de página no debe exceder 100")
    private Integer size = 12;

    @Size(max = 100, message = "El texto de búsqueda no debe exceder 100 caracteres")
    private String busqueda;

    @Size(max = 60, message = "La categoría no debe exceder 60 caracteres")
    private String categoria;

    @Size(max = 50, message = "El ID de servicio no debe exceder 50 caracteres")
    private String idServicio;

    private Boolean forzarActualizacion = false;
}

