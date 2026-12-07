package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.common.ApiResponse;
import com.proyecto.servicios.model.sf.AuthRequest;
import com.proyecto.servicios.model.sf.AuthResponse;
import com.proyecto.servicios.model.sf.CerrarSesionRequest;
import com.proyecto.servicios.model.sf.ConfirmarTotpRequest;
import com.proyecto.servicios.model.sf.Recuperar2FARequest;
import com.proyecto.servicios.model.sf.SesionActivaResponse;
import com.proyecto.servicios.model.sf.TotpSetupResponse;
import com.proyecto.servicios.model.sf.Verificar2FARequest;
import com.proyecto.servicios.service.sf.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/auth")
@Tag(name = "Autenticación", description = "Endpoints para inicio de sesión, verificación 2FA con Google Authenticator y administración de sesión única")
public class AuthController {

    @Autowired
    private AuthService authService;

    @PostMapping("/login")
    @Operation(summary = "Iniciar sesión con control de sesión única y generación de desafío 2FA (Correo OTP o Google Authenticator)")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody AuthRequest request) {
        AuthResponse response = authService.login(request);
        String mensaje;
        if (!Boolean.TRUE.equals(response.getRequiere2fa())) {
            mensaje = "Inicio de sesión exitoso.";
        } else if ("EMAIL_OTP".equalsIgnoreCase(response.getMetodo2fa())) {
            mensaje = "Credenciales válidas. Ingrese el código de 6 dígitos enviado a su correo electrónico.";
        } else {
            mensaje = "Credenciales válidas. Ingrese el código de Google Authenticator.";
        }
        return ResponseEntity.ok(ApiResponse.success(response, mensaje));
    }

    @PostMapping("/2fa/verificar")
    @Operation(summary = "Validar código TOTP de Google Authenticator y emitir token JWT con sesión única")
    public ResponseEntity<ApiResponse<AuthResponse>> verificar2FA(@Valid @RequestBody Verificar2FARequest request) {
        AuthResponse response = authService.verificar2FA(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Verificación con Google Authenticator exitosa. Sesión iniciada."));
    }

    @PostMapping("/2fa/recuperar")
    @Operation(summary = "Recuperar acceso utilizando un código de recuperación 2FA de un solo uso")
    public ResponseEntity<ApiResponse<AuthResponse>> recuperarAcceso2FA(@Valid @RequestBody Recuperar2FARequest request) {
        AuthResponse response = authService.recuperarAcceso2FA(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Acceso recuperado exitosamente."));
    }

    @PostMapping("/2fa/configurar-totp")
    @Operation(summary = "Generar o rotar secreto TOTP de Google Authenticator para el usuario autenticado")
    public ResponseEntity<ApiResponse<TotpSetupResponse>> configurarTotp() {
        TotpSetupResponse response = authService.configurarTotp();
        return ResponseEntity.ok(ApiResponse.success(response, "Configuración de Google Authenticator generada exitosamente."));
    }

    @PostMapping("/2fa/confirmar-totp")
    @Operation(summary = "Confirmar vinculación de Google Authenticator con un código TOTP vigente")
    public ResponseEntity<ApiResponse<Void>> confirmarTotp(@Valid @RequestBody ConfirmarTotpRequest request) {
        authService.confirmarTotp(request);
        return ResponseEntity.ok(ApiResponse.success(null, "Google Authenticator confirmado exitosamente."));
    }

    @PostMapping("/logout")
    @Operation(summary = "Cerrar sesión activa de forma segura en el servidor")
    public ResponseEntity<ApiResponse<Void>> logout(@Valid @RequestBody(required = false) CerrarSesionRequest request) {
        authService.logout(request);
        return ResponseEntity.ok(ApiResponse.success(null, "Sesión cerrada exitosamente."));
    }

    @PostMapping("/sesion-actual")
    @Operation(summary = "Consultar información de la sesión activa actual")
    public ResponseEntity<ApiResponse<SesionActivaResponse>> obtenerSesionActual() {
        SesionActivaResponse response = authService.obtenerSesionActual();
        return ResponseEntity.ok(ApiResponse.success(response, "Sesión activa obtenida exitosamente."));
    }

    @PostMapping("/2fa/regenerar-recuperacion")
    @Operation(summary = "Regenerar códigos de recuperación 2FA para el usuario autenticado")
    public ResponseEntity<ApiResponse<List<String>>> regenerarCodigosRecuperacion() {
        List<String> codigos = authService.regenerarCodigosRecuperacion();
        return ResponseEntity.ok(ApiResponse.success(codigos, "Códigos de recuperación regenerados exitosamente."));
    }
}
