package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Data;

@Data
public class TransaccionConciliarRequest {

    @NotBlank(message = "El folio de la transacción es obligatorio para conciliar")
    @Size(max = 60, message = "El folio no debe exceder 60 caracteres")
    private String folio;

    @NotNull(message = "El resultado confirmado por el proveedor es obligatorio (APROBADA o RECHAZADA)")
    private ResultadoConciliacion resultadoConfirmado;

    @Size(max = 50, message = "El número de autorización no debe exceder 50 caracteres")
    private String numAutorizacion;

    @NotBlank(message = "El motivo de la conciliación es obligatorio para registro de auditoría")
    @Size(max = 255, message = "El motivo de la conciliación no debe exceder 255 caracteres")
    private String motivo;

    public TransaccionConciliarRequest() {
    }

    @Builder
    public TransaccionConciliarRequest(String folio, ResultadoConciliacion resultadoConfirmado,
                                       String numAutorizacion, String motivo) {
        this.folio = folio;
        this.resultadoConfirmado = resultadoConfirmado;
        this.numAutorizacion = numAutorizacion;
        this.motivo = motivo;
    }
}

