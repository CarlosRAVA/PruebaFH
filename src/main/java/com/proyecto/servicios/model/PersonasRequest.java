package com.proyecto.servicios.model;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PersonasRequest {

    private String nombre;
    private String apellidoP;
    private String apellidoMaterno;

    public PersonasRequest() {
    }

    public PersonasRequest(String nombre, String apellidoP, String apellidoMaterno) {
        this.nombre = nombre;
        this.apellidoP = apellidoP;
        this.apellidoMaterno = apellidoMaterno;
    }
}
