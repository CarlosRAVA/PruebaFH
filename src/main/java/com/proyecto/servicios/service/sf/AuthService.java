package com.proyecto.servicios.service.sf;

import com.proyecto.servicios.model.sf.AuthRequest;
import com.proyecto.servicios.model.sf.AuthResponse;
import com.proyecto.servicios.model.sf.CerrarSesionRequest;
import com.proyecto.servicios.model.sf.ConfirmarTotpRequest;
import com.proyecto.servicios.model.sf.Recuperar2FARequest;
import com.proyecto.servicios.model.sf.SesionActivaResponse;
import com.proyecto.servicios.model.sf.TotpSetupResponse;
import com.proyecto.servicios.model.sf.Verificar2FARequest;

import java.util.List;

public interface AuthService {

    AuthResponse login(AuthRequest request);

    AuthResponse verificar2FA(Verificar2FARequest request);

    AuthResponse recuperarAcceso2FA(Recuperar2FARequest request);

    void logout(CerrarSesionRequest request);

    SesionActivaResponse obtenerSesionActual();

    List<String> regenerarCodigosRecuperacion();

    TotpSetupResponse configurarTotp();

    void confirmarTotp(ConfirmarTotpRequest request);
}
