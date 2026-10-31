package com.proyecto.servicios.model;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PersonaResponse extends GenericResponse {
    private String nombre;
    private String apellidoP;
    private String apellidoMaterno;

    public PersonaResponse() {
    }

    public PersonaResponse(String nombre, String apellidoP, String apellidoMaterno) {
        this.nombre = nombre;
        this.apellidoP = apellidoP;
        this.apellidoMaterno = apellidoMaterno;
    }
}
