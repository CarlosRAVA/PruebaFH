package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Codigo2FA;
import com.proyecto.servicios.entity.sf.CodigoRecuperacion2FA;
import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.entity.sf.SesionUsuario;
import com.proyecto.servicios.entity.sf.Usuario;
import com.proyecto.servicios.exceptions.ActiveSessionConflictException;
import com.proyecto.servicios.exceptions.BusinessException;
import com.proyecto.servicios.model.sf.AuthRequest;
import com.proyecto.servicios.model.sf.AuthResponse;
import com.proyecto.servicios.model.sf.CerrarSesionRequest;
import com.proyecto.servicios.model.sf.Recuperar2FARequest;
import com.proyecto.servicios.model.sf.Verificar2FARequest;
import com.proyecto.servicios.repositorys.sf.Codigo2FARepository;
import com.proyecto.servicios.repositorys.sf.CodigoRecuperacion2FARepository;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.repositorys.sf.SesionUsuarioRepository;
import com.proyecto.servicios.repositorys.sf.UsuarioRepository;
import com.proyecto.servicios.security.JwtUtil;
import com.proyecto.servicios.security.TotpUtil;
import com.proyecto.servicios.service.sf.EmailOtpService;
import com.proyecto.servicios.service.sf.Impl.AuthServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthService - Sesiones exclusivas en servidor y 2FA Google Authenticator (TOTP)")
class AuthServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private SesionUsuarioRepository sesionUsuarioRepository;

    @Mock
    private Codigo2FARepository codigo2FARepository;

    @Mock
    private CodigoRecuperacion2FARepository codigoRecuperacion2FARepository;

    @Mock
    private CuentaRepository cuentaRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmailOtpService emailOtpService;

    private JwtUtil jwtUtil;
    private TotpUtil totpUtil;
    private AuthServiceImpl authService;
    private Usuario usuarioMock;
    private Cuenta cuentaMock;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "bXlfc3VwZXJfc2VjcmV0X2tleV9mb3Jfand0X3NpZ25hdHVyZV92ZXJ5X2xvbmc=");
        ReflectionTestUtils.setField(jwtUtil, "expiration", 3600000L);

        totpUtil = new TotpUtil();
        authService = new AuthServiceImpl(
                usuarioRepository,
                sesionUsuarioRepository,
                codigo2FARepository,
                codigoRecuperacion2FARepository,
                cuentaRepository,
                passwordEncoder,
                jwtUtil,
                totpUtil
        );
        ReflectionTestUtils.setField(authService, "emailOtpService", emailOtpService);
        ReflectionTestUtils.setField(authService, "devReturnOtp", true);

        Cliente cliente = new Cliente();
        cliente.setId(5L);
        cliente.setCorreoElectronico("carlos@empresa.com");

        cuentaMock = Cuenta.builder()
                .id(10L)
                .cliente(cliente)
                .numeroCuenta("1234567890")
                .saldo(new BigDecimal("1000.00"))
                .estatus("ACTIVA")
                .build();

        usuarioMock = Usuario.builder()
                .id(1L)
                .cliente(cliente)
                .correo("carlos@empresa.com")
                .password("hashed_pw")
                .rol("ROLE_USER")
                .activo(true)
                .intentosFallidos(0)
                .dobleFactorHabilitado(true)
                .totpConfirmado(false)
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("1. Primer login genera secreto Base32, URI otpauth:// para Google Authenticator y códigos de respaldo")
    void loginGeneraDesafioTotpYSecreto() {
        AuthRequest request = new AuthRequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("Password123!");
        request.setPlataforma("FLUTTER");
        request.setDispositivo("Samsung S24");

        when(usuarioRepository.findByCorreo("carlos@empresa.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("Password123!", "hashed_pw")).thenReturn(true);
        when(sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(1L)).thenReturn(List.of());
        when(codigo2FARepository.countByUsuarioIdAndFechaCreacionAfter(eq(1L), any())).thenReturn(0L);
        when(passwordEncoder.encode(any())).thenReturn("hashed_secret");
        when(codigoRecuperacion2FARepository.findByUsuarioIdAndUsadoFalse(1L)).thenReturn(List.of());

        AuthResponse response = authService.login(request);

        assertTrue(Boolean.TRUE.equals(response.getRequiere2fa()));
        assertTrue(Boolean.TRUE.equals(response.getRequiereConfigurarTotp()));
        assertNotNull(response.getDesafioId());
        assertNotNull(response.getTotpSecret());
        assertNotNull(response.getOtpAuthUrl());
        assertTrue(response.getOtpAuthUrl().startsWith("otpauth://totp/GestoPago:"));
        assertNotNull(response.getCodigosRecuperacionGenerados());
        assertEquals(5, response.getCodigosRecuperacionGenerados().size());
        verify(usuarioRepository, times(1)).save(usuarioMock);
        verify(codigo2FARepository, times(1)).save(any(Codigo2FA.class));
        verify(codigoRecuperacion2FARepository, times(5)).save(any(CodigoRecuperacion2FA.class));
    }

    @Test
    @DisplayName("2. Login con Google Authenticator ya confirmado no vuelve a exponer el secreto TOTP")
    void loginConTotpYaConfirmadoNoExponeSecreto() {
        String secreto = totpUtil.generarSecretoBase32();
        usuarioMock.setTotpSecret(secreto);
        usuarioMock.setTotpConfirmado(true);

        AuthRequest request = new AuthRequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("Password123!");
        request.setPlataforma("WEB");

        when(usuarioRepository.findByCorreo("carlos@empresa.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("Password123!", "hashed_pw")).thenReturn(true);
        when(sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(1L)).thenReturn(List.of());
        when(codigo2FARepository.countByUsuarioIdAndFechaCreacionAfter(eq(1L), any())).thenReturn(0L);
        when(codigoRecuperacion2FARepository.findByUsuarioIdAndUsadoFalse(1L))
                .thenReturn(List.of(CodigoRecuperacion2FA.builder().id(99L).usado(false).build()));

        AuthResponse response = authService.login(request);

        assertTrue(Boolean.TRUE.equals(response.getRequiere2fa()));
        assertFalse(Boolean.TRUE.equals(response.getRequiereConfigurarTotp()));
        assertNull(response.getTotpSecret());
        assertNull(response.getOtpAuthUrl());
        assertNull(response.getCodigosRecuperacionGenerados());
    }

    @Test
    @DisplayName("3. Login bloqueado por sesión activa previa en otra plataforma (409)")
    void loginBloqueadoPorSesionActivaPrevia() {
        AuthRequest request = new AuthRequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("Password123!");
        request.setPlataforma("WEB");

        SesionUsuario sesionActiva = SesionUsuario.builder()
                .id(20L)
                .usuario(usuarioMock)
                .sessionId("sess-flutter-activa")
                .plataforma("FLUTTER")
                .dispositivo("iPhone 15")
                .activa(true)
                .fechaInicio(LocalDateTime.now().minusMinutes(5))
                .fechaExpiracion(LocalDateTime.now().plusMinutes(55))
                .build();

        when(usuarioRepository.findByCorreo("carlos@empresa.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("Password123!", "hashed_pw")).thenReturn(true);
        when(sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(1L)).thenReturn(List.of(sesionActiva));

        ActiveSessionConflictException ex = assertThrows(ActiveSessionConflictException.class,
                () -> authService.login(request));

        assertNotNull(ex.getData());
        verify(codigo2FARepository, never()).save(any());
    }

    @Test
    @DisplayName("4. Login con forzarCierreSesionPrevia=true NO destruye sesión previa hasta aprobar Google Authenticator 2FA")
    void loginForzarCierreSesionPreviaSoloCierraTras2FA() {
        String secreto = totpUtil.generarSecretoBase32();
        usuarioMock.setTotpSecret(secreto);
        usuarioMock.setTotpConfirmado(true);

        AuthRequest request = new AuthRequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("Password123!");
        request.setPlataforma("WEB");
        request.setForzarCierreSesionPrevia(true);

        SesionUsuario sesionPrevia = SesionUsuario.builder()
                .id(20L)
                .usuario(usuarioMock)
                .sessionId("sess-flutter-activa")
                .plataforma("FLUTTER")
                .activa(true)
                .fechaExpiracion(LocalDateTime.now().plusMinutes(55))
                .build();

        when(usuarioRepository.findByCorreo("carlos@empresa.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("Password123!", "hashed_pw")).thenReturn(true);
        when(sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(1L)).thenReturn(List.of(sesionPrevia));
        when(codigo2FARepository.countByUsuarioIdAndFechaCreacionAfter(eq(1L), any())).thenReturn(0L);
        when(codigoRecuperacion2FARepository.findByUsuarioIdAndUsadoFalse(1L))
                .thenReturn(List.of(CodigoRecuperacion2FA.builder().id(99L).usado(false).build()));

        // Paso 1: login genera desafío 2FA pero mantiene intacta la sesión previa
        AuthResponse paso1 = authService.login(request);
        assertTrue(Boolean.TRUE.equals(paso1.getRequiere2fa()));
        assertNull(paso1.getToken());
        assertTrue(Boolean.TRUE.equals(sesionPrevia.getActiva()),
                "La sesión previa NO debe cerrarse antes de aprobar el segundo factor 2FA");

        // Paso 2: verificar2FA con código real de Google Authenticator cierra la sesión anterior y emite JWT
        Codigo2FA desafio = Codigo2FA.builder()
                .id(33L)
                .desafioId(paso1.getDesafioId())
                .usuario(usuarioMock)
                .codigoHash("TOTP_CHALLENGE")
                .plataforma("WEB")
                .dispositivo("WEB")
                .intentosFallidos(0)
                .usado(false)
                .bloqueado(false)
                .forzarCierreSesionPrevia(true)
                .fechaExpiracion(LocalDateTime.now().plusMinutes(4))
                .build();

        Verificar2FARequest verifyReq = new Verificar2FARequest();
        verifyReq.setDesafioId(paso1.getDesafioId());
        verifyReq.setCodigoOtp(totpUtil.generarCodigoActual(secreto));

        when(codigo2FARepository.findByDesafioId(paso1.getDesafioId())).thenReturn(Optional.of(desafio));
        when(cuentaRepository.findByClienteId(5L)).thenReturn(List.of(cuentaMock));

        AuthResponse paso2 = authService.verificar2FA(verifyReq);

        assertFalse(Boolean.TRUE.equals(sesionPrevia.getActiva()));
        assertEquals("REEMPLAZADA_POR_NUEVO_ACCESO", sesionPrevia.getMotivoCierre());
        assertNotNull(paso2.getToken());
        assertEquals(paso2.getSessionId(), jwtUtil.getSessionIdFromToken(paso2.getToken()));
        assertEquals("carlos@empresa.com", jwtUtil.getUsernameFromToken(paso2.getToken()));
        assertEquals("1234567890", paso2.getNumeroCuenta());
        verify(sesionUsuarioRepository, times(2)).save(any(SesionUsuario.class));
    }

    @Test
    @DisplayName("5. Verificar 2FA con código real de Google Authenticator confirma TOTP, crea sesión y emite JWT")
    void verificar2FAConTotpRealExitoso() {
        String secreto = totpUtil.generarSecretoBase32();
        usuarioMock.setTotpSecret(secreto);
        usuarioMock.setTotpConfirmado(false);
        String codigoActual = totpUtil.generarCodigoActual(secreto);

        Codigo2FA desafio = Codigo2FA.builder()
                .id(30L)
                .desafioId("des-123")
                .usuario(usuarioMock)
                .codigoHash("TOTP_CHALLENGE")
                .plataforma("FLUTTER")
                .dispositivo("Pixel")
                .intentosFallidos(0)
                .usado(false)
                .bloqueado(false)
                .fechaExpiracion(LocalDateTime.now().plusMinutes(4))
                .build();

        Verificar2FARequest request = new Verificar2FARequest();
        request.setDesafioId("des-123");
        request.setCodigoOtp(codigoActual);

        when(codigo2FARepository.findByDesafioId("des-123")).thenReturn(Optional.of(desafio));
        when(sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(1L)).thenReturn(List.of());
        when(cuentaRepository.findByClienteId(5L)).thenReturn(List.of(cuentaMock));

        AuthResponse response = authService.verificar2FA(request);

        assertTrue(Boolean.TRUE.equals(usuarioMock.getTotpConfirmado()));
        assertNotNull(usuarioMock.getUltimoPasoTotp());
        assertTrue(Boolean.TRUE.equals(desafio.getUsado()));
        assertNotNull(desafio.getFechaUso());
        assertNotNull(response.getToken());
        assertNotNull(response.getSessionId());
        assertEquals(response.getSessionId(), jwtUtil.getSessionIdFromToken(response.getToken()));
        assertEquals("FLUTTER", response.getPlataforma());
        verify(usuarioRepository, times(1)).save(usuarioMock);
        verify(sesionUsuarioRepository, times(1)).save(any(SesionUsuario.class));
    }

    @Test
    @DisplayName("6. Verificar 2FA rechaza reutilización del mismo código TOTP en la misma ventana de 30s")
    void verificar2FARechazaReutilizacionMismaVentana() {
        String secreto = totpUtil.generarSecretoBase32();
        long pasoActual = Instant.now().getEpochSecond() / 30L;
        usuarioMock.setTotpSecret(secreto);
        usuarioMock.setTotpConfirmado(true);
        usuarioMock.setUltimoPasoTotp(pasoActual + 1);
        String codigoActual = totpUtil.generarCodigoEnPaso(secreto, pasoActual);

        Codigo2FA desafio = Codigo2FA.builder()
                .id(31L)
                .desafioId("des-replay")
                .usuario(usuarioMock)
                .codigoHash("TOTP_CHALLENGE")
                .plataforma("WEB")
                .intentosFallidos(0)
                .usado(false)
                .bloqueado(false)
                .fechaExpiracion(LocalDateTime.now().plusMinutes(4))
                .build();

        Verificar2FARequest request = new Verificar2FARequest();
        request.setDesafioId("des-replay");
        request.setCodigoOtp(codigoActual);

        when(codigo2FARepository.findByDesafioId("des-replay")).thenReturn(Optional.of(desafio));

        assertThrows(BusinessException.class, () -> authService.verificar2FA(request));
        verify(sesionUsuarioRepository, never()).save(any());
    }

    @Test
    @DisplayName("7. Verificar 2FA expirado lanza BadCredentialsException")
    void verificar2FAExpirado() {
        Codigo2FA desafio = Codigo2FA.builder()
                .desafioId("des-exp")
                .usuario(usuarioMock)
                .codigoHash("TOTP_CHALLENGE")
                .usado(false)
                .bloqueado(false)
                .fechaExpiracion(LocalDateTime.now().minusMinutes(1))
                .build();

        Verificar2FARequest request = new Verificar2FARequest();
        request.setDesafioId("des-exp");
        request.setCodigoOtp("123456");

        when(codigo2FARepository.findByDesafioId("des-exp")).thenReturn(Optional.of(desafio));

        assertThrows(BadCredentialsException.class, () -> authService.verificar2FA(request));
    }

    @Test
    @DisplayName("8. Verificar 2FA con desafío ya usado rechaza reutilización")
    void verificar2FADesafioYaUsadoRechazado() {
        Codigo2FA desafio = Codigo2FA.builder()
                .desafioId("des-usado")
                .usuario(usuarioMock)
                .codigoHash("TOTP_CHALLENGE")
                .usado(true)
                .bloqueado(false)
                .fechaExpiracion(LocalDateTime.now().plusMinutes(3))
                .build();

        Verificar2FARequest request = new Verificar2FARequest();
        request.setDesafioId("des-usado");
        request.setCodigoOtp("123456");

        when(codigo2FARepository.findByDesafioId("des-usado")).thenReturn(Optional.of(desafio));

        assertThrows(BusinessException.class, () -> authService.verificar2FA(request));
    }

    @Test
    @DisplayName("9. Verificar 2FA bloquea desafío al 3er intento fallido de código TOTP")
    void verificar2FABloqueaAlTercerIntento() {
        String secreto = totpUtil.generarSecretoBase32();
        usuarioMock.setTotpSecret(secreto);
        String codigoValido = totpUtil.generarCodigoActual(secreto);
        String codigoInvalido = codigoValido.equals("000000") ? "999999" : "000000";

        Codigo2FA desafio = Codigo2FA.builder()
                .desafioId("des-3")
                .usuario(usuarioMock)
                .codigoHash("TOTP_CHALLENGE")
                .intentosFallidos(2)
                .usado(false)
                .bloqueado(false)
                .fechaExpiracion(LocalDateTime.now().plusMinutes(3))
                .build();

        Verificar2FARequest request = new Verificar2FARequest();
        request.setDesafioId("des-3");
        request.setCodigoOtp(codigoInvalido);

        when(codigo2FARepository.findByDesafioId("des-3")).thenReturn(Optional.of(desafio));

        assertThrows(BusinessException.class, () -> authService.verificar2FA(request));
        assertTrue(Boolean.TRUE.equals(desafio.getBloqueado()));
        assertEquals(3, desafio.getIntentosFallidos());
        verify(codigo2FARepository, times(1)).save(desafio);
    }

    @Test
    @DisplayName("10. Rate-limiting bloquea generación excesiva de desafíos 2FA")
    void loginRateLimit2FA() {
        AuthRequest request = new AuthRequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("Password123!");

        when(usuarioRepository.findByCorreo("carlos@empresa.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("Password123!", "hashed_pw")).thenReturn(true);
        when(sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(1L)).thenReturn(List.of());
        when(codigo2FARepository.countByUsuarioIdAndFechaCreacionAfter(eq(1L), any())).thenReturn(3L);

        assertThrows(BusinessException.class, () -> authService.login(request));
    }

    @Test
    @DisplayName("11. Login bloquea usuario temporalmente al 5to intento fallido de contraseña")
    void loginBloqueaUsuarioPorIntentosFallidos() {
        usuarioMock.setIntentosFallidos(4);

        AuthRequest request = new AuthRequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("mala");

        when(usuarioRepository.findByCorreo("carlos@empresa.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("mala", "hashed_pw")).thenReturn(false);

        assertThrows(BadCredentialsException.class, () -> authService.login(request));
        assertEquals(5, usuarioMock.getIntentosFallidos());
        assertNotNull(usuarioMock.getBloqueadoHasta());
        verify(usuarioRepository, times(1)).save(usuarioMock);
    }

    @Test
    @DisplayName("12. Recuperación 2FA con contraseña válida + código de emergencia marca código como usado y emite JWT")
    void recuperarAcceso2FAExitoso() {
        CodigoRecuperacion2FA rec = CodigoRecuperacion2FA.builder()
                .id(40L)
                .usuario(usuarioMock)
                .codigoHash("hashed_rec")
                .usado(false)
                .build();

        Recuperar2FARequest request = new Recuperar2FARequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("Password123!");
        request.setCodigoRecuperacion("abcd1234");
        request.setPlataforma("WEB");

        when(usuarioRepository.findByCorreo("carlos@empresa.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("Password123!", "hashed_pw")).thenReturn(true);
        when(codigoRecuperacion2FARepository.findByUsuarioIdAndUsadoFalse(1L)).thenReturn(List.of(rec));
        when(passwordEncoder.matches("ABCD1234", "hashed_rec")).thenReturn(true);
        when(sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(1L)).thenReturn(List.of());
        when(cuentaRepository.findByClienteId(5L)).thenReturn(List.of(cuentaMock));

        AuthResponse response = authService.recuperarAcceso2FA(request);

        assertTrue(Boolean.TRUE.equals(rec.getUsado()));
        assertNotNull(response.getToken());
        assertEquals(response.getSessionId(), jwtUtil.getSessionIdFromToken(response.getToken()));
        verify(sesionUsuarioRepository, times(1)).save(any(SesionUsuario.class));
    }

    @Test
    @DisplayName("13. Logout invalida la sesión activa en el servidor")
    void logoutCierraSesionActiva() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "carlos@empresa.com",
                        "sess-actual-1",
                        List.of(new SimpleGrantedAuthority("ROLE_USER"))
                )
        );

        SesionUsuario sesion = SesionUsuario.builder()
                .id(50L)
                .usuario(usuarioMock)
                .sessionId("sess-actual-1")
                .plataforma("WEB")
                .activa(true)
                .build();

        when(sesionUsuarioRepository.findBySessionId("sess-actual-1")).thenReturn(Optional.of(sesion));

        authService.logout(new CerrarSesionRequest());

        assertFalse(Boolean.TRUE.equals(sesion.getActiva()));
        assertEquals("LOGOUT_USUARIO", sesion.getMotivoCierre());
        assertNotNull(sesion.getFechaCierre());
        verify(sesionUsuarioRepository, times(1)).save(sesion);
    }

    @Test
    @DisplayName("14. TotpUtil genera secreto Base32 válido y valida códigos RFC 6238 en ventana de 30s")
    void totpUtilGeneraYValidaEnVentanaTiempo() {
        String secreto = totpUtil.generarSecretoBase32();
        assertNotNull(secreto);
        assertEquals(32, secreto.length());

        String uri = totpUtil.generarOtpAuthUrl("carlos@empresa.com", "GestoPago", secreto);
        assertTrue(uri.startsWith("otpauth://totp/GestoPago:carlos%40empresa.com?secret=" + secreto));

        long epochBase = 1_700_000_010L;
        String codigo = totpUtil.generarCodigoEnPaso(secreto, epochBase / 30L);
        assertEquals(6, codigo.length());

        Long pasoExacto = totpUtil.verificarCodigoYObtenerPaso(secreto, codigo, epochBase);
        assertEquals(epochBase / 30L, pasoExacto);

        Long pasoTolerancia = totpUtil.verificarCodigoYObtenerPaso(secreto, codigo, epochBase + 30L);
        assertEquals(epochBase / 30L, pasoTolerancia);

        Long fueraDeVentana = totpUtil.verificarCodigoYObtenerPaso(secreto, codigo, epochBase + 120L);
        assertNull(fueraDeVentana);
    }

    @Test
    @DisplayName("15. Login con metodo2fa=EMAIL_OTP genera código de 6 dígitos hasheado, envía correo y valida verificación")
    void loginYVerificacionConEmailOtp6Digitos() {
        AuthRequest request = new AuthRequest();
        request.setCorreo("carlos@empresa.com");
        request.setPassword("Password123!");
        request.setPlataforma("FLUTTER");
        request.setMetodo2fa("EMAIL_OTP");

        when(usuarioRepository.findByCorreo("carlos@empresa.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("Password123!", "hashed_pw")).thenReturn(true);
        when(sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(1L)).thenReturn(List.of());
        when(codigo2FARepository.countByUsuarioIdAndFechaCreacionAfter(eq(1L), any())).thenReturn(0L);
        when(passwordEncoder.encode(any())).thenAnswer(inv -> "ENC_" + inv.getArgument(0));
        when(codigoRecuperacion2FARepository.findByUsuarioIdAndUsadoFalse(1L))
                .thenReturn(List.of(CodigoRecuperacion2FA.builder().id(99L).usado(false).build()));
        when(emailOtpService.enviarCodigoOtp(eq("carlos@empresa.com"), any(), eq("FLUTTER"), eq(5))).thenReturn(true);

        AuthResponse paso1 = authService.login(request);

        assertTrue(Boolean.TRUE.equals(paso1.getRequiere2fa()));
        assertEquals("EMAIL_OTP", paso1.getMetodo2fa());
        assertFalse(Boolean.TRUE.equals(paso1.getRequiereConfigurarTotp()));
        assertNull(paso1.getCodigoOtpDemo());

        var captor = org.mockito.ArgumentCaptor.forClass(Codigo2FA.class);
        verify(codigo2FARepository).save(captor.capture());
        Codigo2FA guardado = captor.getValue();
        assertEquals("EMAIL_OTP", guardado.getCanal());
        assertTrue(guardado.getCodigoHash().startsWith("ENC_"));
        String codigoGenerado = guardado.getCodigoHash().substring(4);
        assertTrue(codigoGenerado.matches("^[0-9]{6}$"));
        verify(emailOtpService, times(1)).enviarCodigoOtp("carlos@empresa.com", codigoGenerado, "FLUTTER", 5);

        // Verificar OTP inválido falla y luego OTP válido emite JWT
        when(codigo2FARepository.findByDesafioId(paso1.getDesafioId())).thenReturn(Optional.of(guardado));
        when(passwordEncoder.matches("000000", guardado.getCodigoHash())).thenReturn(false);

        Verificar2FARequest badReq = new Verificar2FARequest();
        badReq.setDesafioId(paso1.getDesafioId());
        badReq.setCodigoOtp("000000");
        assertThrows(BadCredentialsException.class, () -> authService.verificar2FA(badReq));
        assertEquals(1, guardado.getIntentosFallidos());

        when(passwordEncoder.matches(codigoGenerado, guardado.getCodigoHash())).thenReturn(true);
        when(cuentaRepository.findByClienteId(5L)).thenReturn(List.of(cuentaMock));

        Verificar2FARequest okReq = new Verificar2FARequest();
        okReq.setDesafioId(paso1.getDesafioId());
        okReq.setCodigoOtp(codigoGenerado);

        AuthResponse paso2 = authService.verificar2FA(okReq);
        assertNotNull(paso2.getToken());
        assertTrue(Boolean.TRUE.equals(guardado.getUsado()));
    }
}
