package com.proyecto.servicios.model.sf;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

/**
 * DTO para recepción de solicitudes de transacciones de pago/recarga (Gestopago sendTx).
 * Aplica Bean Validation estricto para evitar parámetros inválidos, montos manipulados o incompletos.
 */
@Data
public class TransaccionRequest {

    @NotBlank(message = "La clave de idempotencia es obligatoria para garantizar la unicidad de la operación")
    @Size(max = 100, message = "La clave de idempotencia no debe exceder 100 caracteres")
    private String claveIdempotencia;

    @NotBlank(message = "El número de cuenta de débito es obligatorio")
    @Size(max = 20, message = "El número de cuenta no debe exceder 20 caracteres")
    private String numeroCuenta;

    @NotBlank(message = "El ID del servicio es obligatorio")
    @Size(max = 50, message = "El ID del servicio no debe exceder 50 caracteres")
    @Pattern(regexp = "^[0-9]+$", message = "El ID del servicio debe ser numérico")
    private String idServicio;

    @NotBlank(message = "El ID del producto es obligatorio")
    @Size(max = 50, message = "El ID del producto no debe exceder 50 caracteres")
    @Pattern(regexp = "^[0-9]+$", message = "El ID del producto debe ser numérico")
    private String idProducto;

    @NotNull(message = "El monto de la operación es obligatorio")
    @Positive(message = "El monto debe ser un valor positivo mayor a cero")
    @DecimalMin(value = "1.00", message = "El monto mínimo permitido es de $1.00")
    @Digits(integer = 10, fraction = 2, message = "El monto debe tener máximo 10 dígitos enteros y 2 decimales")
    private BigDecimal monto;

    @NotBlank(message = "La referencia del servicio (número telefónico, medidor o contrato) es obligatoria")
    @Size(min = 4, max = 50, message = "La referencia debe contener entre 4 y 50 caracteres")
    private String referencia;

    public TransaccionRequest() {
    }

    @Builder
    public TransaccionRequest(String claveIdempotencia, String numeroCuenta, String idServicio,
                              String idProducto, BigDecimal monto, String referencia) {
        this.claveIdempotencia = claveIdempotencia;
        this.numeroCuenta = numeroCuenta;
        this.idServicio = idServicio;
        this.idProducto = idProducto;
        this.monto = monto;
        this.referencia = referencia;
    }
}
