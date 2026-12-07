package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ProductoDetalleRequest {

    @Size(max = 50, message = "El ID del servicio no debe exceder 50 caracteres")
    private String idServicio;

    @NotBlank(message = "El ID del producto es obligatorio")
    @Size(max = 50, message = "El ID del producto no debe exceder 50 caracteres")
    private String idProducto;
}

