package com.proyecto.servicios.model.sf;

import lombok.Builder;
import lombok.Data;

@Data
public class AuthResponse {
    private String token;
    private String tipoToken;
    private Long expiraEn;

    public AuthResponse() {
    }

    public AuthResponse(String token) {
        this.token = token;
        this.tipoToken = "Bearer";
    }

    @Builder
    public AuthResponse(String token, String tipoToken, Long expiraEn) {
        this.token = token;
        this.tipoToken = tipoToken != null ? tipoToken : "Bearer";
        this.expiraEn = expiraEn;
    }
}
