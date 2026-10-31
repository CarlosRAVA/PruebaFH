package com.proyecto.servicios.model;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class GenericResponse {
    private Integer codigo;
    private String mensaje;

    public GenericResponse() {
    }

    public GenericResponse(Integer codigo, String mensaje) {
        this.codigo = codigo;
        this.mensaje = mensaje;
    }
}
