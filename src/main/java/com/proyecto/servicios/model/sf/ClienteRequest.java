package com.proyecto.servicios.model.sf;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class ClienteRequest {
    @NotBlank(message = "El nombre es obligatorio.")
    @Size(min = 2, max = 50, message = "El nombre debe tener entre 2 y 50 caracteres.")
    @Pattern(regexp = "^[a-zA-ZáéíóúÁÉÍÓÚñÑ\\s]+$", message = "El nombre solo puede contener letras y espacios.")
    private String nombre;

    @Size(max = 50, message = "El segundo nombre debe tener máximo 50 caracteres.")
    @Pattern(regexp = "^[a-zA-ZáéíóúÁÉÍÓÚñÑ\\s]*$", message = "El segundo nombre solo puede contener letras y espacios.")
    private String segundoNombre;

    @NotBlank(message = "El apellido paterno es obligatorio.")
    @Size(min = 2, max = 50, message = "El apellido paterno debe tener entre 2 y 50 caracteres.")
    @Pattern(regexp = "^[a-zA-ZáéíóúÁÉÍÓÚñÑ\\s]+$", message = "El apellido paterno solo puede contener letras y espacios.")
    private String apellidoPaterno;

    @NotBlank(message = "El apellido materno es obligatorio.")
    @Size(min = 2, max = 50, message = "El apellido materno debe tener entre 2 y 50 caracteres.")
    @Pattern(regexp = "^[a-zA-ZáéíóúÁÉÍÓÚñÑ\\s]+$", message = "El apellido materno solo puede contener letras y espacios.")
    private String apellidoMaterno;

    @NotNull(message = "La fecha de nacimiento es obligatoria.")
    @Past(message = "La fecha de nacimiento debe ser una fecha pasada.")
    private LocalDate fechaNacimiento;

    @NotBlank(message = "La CURP es obligatoria.")
    @Pattern(regexp = "^[A-Z]{4}\\d{6}[HM][A-Z]{5}[A-Z0-9]\\d$", message = "El formato de la CURP es inválido (18 caracteres).")
    private String curp;

    @NotBlank(message = "El RFC es obligatorio.")
    @Pattern(regexp = "^[A-Z&Ñ]{3,4}\\d{6}[A-V1-9][A-Z1-9][0-9A]$", message = "El formato del RFC es inválido (12 o 13 caracteres).")
    private String rfc;

    @NotBlank(message = "El sexo es obligatorio.")
    @Pattern(regexp = "^(?i)(Hombre|Mujer|Otro)$", message = "El sexo debe ser Hombre, Mujer u Otro")
    private String sexo;

    @NotNull(message = "La nacionalidad es obligatoria.")
    private Long paisNacionalidadId;

    @NotBlank(message = "El estado civil es obligatorio.")
    private String estadoCivil;

    @NotBlank(message = "El correo electrónico es obligatorio.")
    @Email(message = "El formato del correo electrónico es inválido.")
    @Size(max = 100, message = "El correo electrónico debe tener máximo 100 caracteres.")
    private String correoElectronico;

    @NotNull(message = "El teléfono móvil es obligatorio.")
    @Min(value = 1000000000L, message = "El teléfono móvil debe tener 10 dígitos numéricos sin cero inicial.")
    @Max(value = 9999999999L, message = "El teléfono móvil debe tener 10 dígitos numéricos.")
    private Long telefonoMovil;

    @Min(value = 1000000000L, message = "El teléfono alternativo debe tener 10 dígitos numéricos sin cero inicial.")
    @Max(value = 9999999999L, message = "El teléfono alternativo debe tener 10 dígitos numéricos.")
    private Long telefonoAlternativo;

    @NotBlank(message = "La ocupación es obligatoria.")
    private String ocupacion;

    @NotBlank(message = "La empresa o institución es obligatoria.")
    private String empresa;

    @NotNull(message = "El ingreso mensual es obligatorio.")
    @Positive(message = "El ingreso mensual debe ser mayor a cero.")
    private BigDecimal ingresoMensual;

    @Valid
    @NotNull(message = "Los datos de domicilio son obligatorios.")
    private DomicilioRequest domicilio;

    @NotBlank(message = "La contraseña es obligatoria.")
    @Pattern(
            regexp = "^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=!]).{8,}$",
            message = "La contraseña debe tener mínimo 8 caracteres con mayúscula, minúscula, número y símbolo (@#$%^&+=!)."
    )
    private String password;
}
