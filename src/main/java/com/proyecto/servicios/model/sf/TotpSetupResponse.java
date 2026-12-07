package com.proyecto.servicios.model.sf;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
public class TotpSetupResponse {

    private String correo;
    private String totpSecret;
    private String otpAuthUrl;
    private List<String> codigosRecuperacion;

    public TotpSetupResponse() {
    }

    @Builder
    public TotpSetupResponse(String correo, String totpSecret, String otpAuthUrl, List<String> codigosRecuperacion) {
        this.correo = correo;
        this.totpSecret = totpSecret;
        this.otpAuthUrl = otpAuthUrl;
        this.codigosRecuperacion = codigosRecuperacion;
    }
}

