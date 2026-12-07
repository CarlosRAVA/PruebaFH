package com.proyecto.servicios.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.exceptions.ActiveSessionConflictException;
import com.proyecto.servicios.exceptions.GlobalExceptionHandler;
import com.proyecto.servicios.model.sf.AuthRequest;
import com.proyecto.servicios.model.sf.AuthResponse;
import com.proyecto.servicios.model.sf.CerrarSesionRequest;
import com.proyecto.servicios.model.sf.ConfirmarTotpRequest;
import com.proyecto.servicios.model.sf.Recuperar2FARequest;
import com.proyecto.servicios.model.sf.SesionActivaResponse;
import com.proyecto.servicios.model.sf.TotpSetupResponse;
import com.proyecto.servicios.model.sf.Verificar2FARequest;
import com.proyecto.servicios.service.sf.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthController - login, 2FA Google Authenticator, sesiones exclusivas y logout")
class AuthControllerTest {

    private MockMvc mockMvc;

    @Mock
    private AuthService authService;

    @InjectMocks
    private AuthController authController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(authController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("Login correcto aunque el cliente envíe omitir2fa=true en JSON -> exige 2FA (no entrega JWT)")
    void loginNoPermiteOmitir2FA() throws Exception {
        AuthResponse response2fa = AuthResponse.builder()
                .requiere2fa(true)
                .desafioId("desafio-obligatorio-2fa")
                .plataforma("WEB")
                .correo("carlos@empresa.com")
                .build();

        when(authService.login(any(AuthRequest.class))).thenReturn(response2fa);

        String payloadConIntentoBypass = """
                {
                  "correo": "carlos@empresa.com",
                  "password": "Password123!",
                  "plataforma": "WEB",
                  "omitir2fa": true
                }
                """;

        mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payloadConIntentoBypass))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.requiere2fa").value(true))
                .andExpect(jsonPath("$.data.desafioId").value("desafio-obligatorio-2fa"))
                .andExpect(jsonPath("$.data.token").doesNotExist());
    }

    @Test
    @DisplayName("Login correcto con desafío Google Authenticator -> 200 con desafioId y otpAuthUrl")
    void loginRequiere2FA() throws Exception {
        AuthRequest request = new AuthRequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("Password123!");
        request.setPlataforma("WEB");

        AuthResponse response2fa = AuthResponse.builder()
                .requiere2fa(true)
                .desafioId("desafio-uuid-123")
                .requiereConfigurarTotp(true)
                .totpSecret("JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP")
                .otpAuthUrl("otpauth://totp/GestoPago:carlos%40empresa.com?secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP&issuer=GestoPago&algorithm=SHA1&digits=6&period=30")
                .codigosRecuperacionGenerados(List.of("ABCD1234", "EFGH5678"))
                .plataforma("WEB")
                .correo("carlos@empresa.com")
                .build();

        when(authService.login(any(AuthRequest.class))).thenReturn(response2fa);

        mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.requiere2fa").value(true))
                .andExpect(jsonPath("$.data.desafioId").value("desafio-uuid-123"))
                .andExpect(jsonPath("$.data.requiereConfigurarTotp").value(true))
                .andExpect(jsonPath("$.data.totpSecret").value("JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP"))
                .andExpect(jsonPath("$.data.otpAuthUrl").exists());
    }

    @Test
    @DisplayName("Login con sesión activa en otra plataforma -> 409 Conflict")
    void loginConConflictoSesionActiva() throws Exception {
        AuthRequest request = new AuthRequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("Password123!");
        request.setPlataforma("WEB");

        SesionActivaResponse sesionPrevia = SesionActivaResponse.builder()
                .sessionId("sess-flutter-1")
                .correo("carlos@empresa.com")
                .plataforma("FLUTTER")
                .dispositivo("Pixel 8")
                .activa(true)
                .build();

        when(authService.login(any(AuthRequest.class)))
                .thenThrow(new ActiveSessionConflictException(
                        "Ya existe una sesión activa en la plataforma FLUTTER.", sesionPrevia));

        mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.plataforma").value("FLUTTER"))
                .andExpect(jsonPath("$.data.sessionId").value("sess-flutter-1"));
    }

    @Test
    @DisplayName("Verificar código de Google Authenticator válido -> 200 con token y sessionId")
    void verificar2FAValido() throws Exception {
        Verificar2FARequest request = new Verificar2FARequest();
        request.setDesafioId("desafio-uuid-123");
        request.setCodigoOtp("654321");

        AuthResponse response = AuthResponse.builder()
                .token("jwt.token.valido")
                .tipoToken("Bearer")
                .expiraEn(3600000L)
                .requiere2fa(false)
                .sessionId("sess-web-999")
                .plataforma("WEB")
                .correo("carlos@empresa.com")
                .rol("ROLE_USER")
                .build();

        when(authService.verificar2FA(any(Verificar2FARequest.class))).thenReturn(response);

        mockMvc.perform(post("/auth/2fa/verificar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").value("jwt.token.valido"))
                .andExpect(jsonPath("$.data.sessionId").value("sess-web-999"));
    }

    @Test
    @DisplayName("Verificar 2FA con código TOTP inválido en formato -> 400 Bad Request")
    void verificar2FAFormatoInvalido() throws Exception {
        Verificar2FARequest request = new Verificar2FARequest();
        request.setDesafioId("");
        request.setCodigoOtp("12ab");

        mockMvc.perform(post("/auth/2fa/verificar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.desafioId").exists())
                .andExpect(jsonPath("$.errors.codigoOtp").exists());
    }

    @Test
    @DisplayName("Recuperar acceso 2FA con contraseña y código de respaldo -> 200 con token")
    void recuperarAcceso2FA() throws Exception {
        Recuperar2FARequest request = new Recuperar2FARequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("Password123!");
        request.setCodigoRecuperacion("ABCD1234");
        request.setPlataforma("FLUTTER");

        AuthResponse response = AuthResponse.builder()
                .token("jwt.recuperado")
                .tipoToken("Bearer")
                .expiraEn(3600000L)
                .sessionId("sess-rec-1")
                .plataforma("FLUTTER")
                .build();

        when(authService.recuperarAcceso2FA(any(Recuperar2FARequest.class))).thenReturn(response);

        mockMvc.perform(post("/auth/2fa/recuperar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").value("jwt.recuperado"));
    }

    @Test
    @DisplayName("Recuperar acceso 2FA sin contraseña -> 400 Bad Request")
    void recuperarAcceso2FASinPasswordRetorna400() throws Exception {
        Recuperar2FARequest request = new Recuperar2FARequest();
        request.setCorreo("carlos@empresa.com");
        request.setCodigoRecuperacion("ABCD1234");

        mockMvc.perform(post("/auth/2fa/recuperar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    @DisplayName("Confirmar Google Authenticator con código de 6 dígitos -> 200 OK")
    void confirmarTotpValido() throws Exception {
        ConfirmarTotpRequest request = new ConfirmarTotpRequest();
        request.setCodigoOtp("123456");

        doNothing().when(authService).confirmarTotp(any(ConfirmarTotpRequest.class));

        mockMvc.perform(post("/auth/2fa/confirmar-totp")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("Configurar o rotar secreto de Google Authenticator -> 200 OK")
    void configurarTotp() throws Exception {
        TotpSetupResponse setup = TotpSetupResponse.builder()
                .correo("carlos@empresa.com")
                .totpSecret("JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP")
                .otpAuthUrl("otpauth://totp/GestoPago:carlos%40empresa.com?secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP")
                .codigosRecuperacion(List.of("AAA11111", "BBB22222"))
                .build();

        when(authService.configurarTotp()).thenReturn(setup);

        mockMvc.perform(post("/auth/2fa/configurar-totp")
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totpSecret").value("JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP"))
                .andExpect(jsonPath("$.data.otpAuthUrl").exists());
    }

    @Test
    @DisplayName("Logout -> 200 OK")
    void logoutCorrecto() throws Exception {
        CerrarSesionRequest request = new CerrarSesionRequest();
        request.setMotivo("Cierre manual");

        doNothing().when(authService).logout(any());

        mockMvc.perform(post("/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("Credenciales inválidas -> 401")
    void credencialesInvalidas() throws Exception {
        AuthRequest request = new AuthRequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("incorrecta");

        when(authService.login(any(AuthRequest.class)))
                .thenThrow(new BadCredentialsException("Credenciales de autenticación inválidas."));

        mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("Datos de login inválidos -> 400")
    void datosInvalidos() throws Exception {
        AuthRequest request = new AuthRequest();
        request.setCorreo("no-es-correo");
        request.setPassword("");

        mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.correo").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }
}
