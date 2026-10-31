package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Data;

@Data
public class TransaccionConsultaRequest {

    @Size(max = 60, message = "El folio no debe exceder 60 caracteres")
    private String folio;

    @Size(max = 100, message = "La clave de idempotencia no debe exceder 100 caracteres")
    private String claveIdempotencia;

    public TransaccionConsultaRequest() {
    }

    @Builder
    public TransaccionConsultaRequest(String folio, String claveIdempotencia) {
        this.folio = folio;
        this.claveIdempotencia = claveIdempotencia;
    }
}

