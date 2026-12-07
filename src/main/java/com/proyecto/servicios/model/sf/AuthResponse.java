package com.proyecto.servicios.model.sf;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AuthResponse {

    private String token;
    private String tipoToken;
    private Long expiraEn;
    private Boolean requiere2fa;
    private String desafioId;
    private String metodo2fa;
    private String codigoOtpDemo;
    private Boolean requiereConfigurarTotp;
    private String totpSecret;
    private String otpAuthUrl;
    private List<String> codigosRecuperacionGenerados;
    private String sessionId;
    private String plataforma;
    private String correo;
    private String rol;
    private Long clienteId;
    private String numeroCuenta;

    public AuthResponse() {
    }

    public AuthResponse(String token) {
        this.token = token;
        this.tipoToken = "Bearer";
    }

    public AuthResponse(String token, String tipoToken, Long expiraEn) {
        this.token = token;
        this.tipoToken = tipoToken != null ? tipoToken : "Bearer";
        this.expiraEn = expiraEn;
    }

    @Builder
    public AuthResponse(String token, String tipoToken, Long expiraEn, Boolean requiere2fa, String desafioId,
            String metodo2fa, String codigoOtpDemo, Boolean requiereConfigurarTotp, String totpSecret,
            String otpAuthUrl, List<String> codigosRecuperacionGenerados, String sessionId,
            String plataforma, String correo, String rol, Long clienteId, String numeroCuenta) {
        this.token = token;
        this.tipoToken = tipoToken != null ? tipoToken : (token != null ? "Bearer" : null);
        this.expiraEn = expiraEn;
        this.requiere2fa = requiere2fa;
        this.desafioId = desafioId;
        this.metodo2fa = metodo2fa;
        this.codigoOtpDemo = codigoOtpDemo;
        this.requiereConfigurarTotp = requiereConfigurarTotp;
        this.totpSecret = totpSecret;
        this.otpAuthUrl = otpAuthUrl;
        this.codigosRecuperacionGenerados = codigosRecuperacionGenerados;
        this.sessionId = sessionId;
        this.plataforma = plataforma;
        this.correo = correo;
        this.rol = rol;
        this.clienteId = clienteId;
        this.numeroCuenta = numeroCuenta;
    }
}
