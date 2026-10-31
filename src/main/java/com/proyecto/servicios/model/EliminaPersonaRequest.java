package com.proyecto.servicios.model;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EliminaPersonaRequest {
    private String nombre;

    public EliminaPersonaRequest() {
    }

    public EliminaPersonaRequest(String nombre) {
        this.nombre = nombre;
    }
}
