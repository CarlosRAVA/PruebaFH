package com.proyecto.servicios.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.client.GestoPagoTxClient;
import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.SesionUsuario;
import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.entity.sf.Usuario;
import com.proyecto.servicios.exceptions.DuplicateResourceException;
import com.proyecto.servicios.exceptions.UnauthorizedAccessException;
import com.proyecto.servicios.model.gestopago.GestoPagoTxXmlResponse;
import com.proyecto.servicios.model.sf.AuthRequest;
import com.proyecto.servicios.model.sf.ConfirmarTotpRequest;
import com.proyecto.servicios.model.sf.CuentaSearchRequest;
import com.proyecto.servicios.model.sf.Recuperar2FARequest;
import com.proyecto.servicios.model.sf.TransaccionRequest;
import com.proyecto.servicios.model.sf.UsuarioCreateRequest;
import com.proyecto.servicios.model.sf.UsuarioUpdateRequest;
import com.proyecto.servicios.repositorys.sf.ClienteRepository;
import com.proyecto.servicios.repositorys.sf.Codigo2FARepository;
import com.proyecto.servicios.repositorys.sf.CodigoRecuperacion2FARepository;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.repositorys.sf.SesionUsuarioRepository;
import com.proyecto.servicios.repositorys.sf.TransaccionRepository;
import com.proyecto.servicios.repositorys.sf.UsuarioRepository;
import com.proyecto.servicios.service.ProductService;
import com.proyecto.servicios.service.sf.Impl.AuthServiceImpl;
import com.proyecto.servicios.service.sf.Impl.CuentaServiceImpl;
import com.proyecto.servicios.service.sf.Impl.TransaccionHelperImpl;
import com.proyecto.servicios.service.sf.Impl.TransaccionServiceImpl;
import com.proyecto.servicios.service.sf.Impl.UsuarioServiceImpl;
import com.proyecto.servicios.util.XmlSecurityUtils;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Seguridad y Hardening - Pruebas contra amenazas de sistema de pagos")
class SecurityHardeningTest {

    private static final String TEST_SECRET = "test_secret_key_for_gestopago_payment_security_hardening_2026!";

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
    private ClienteRepository clienteRepository;
    @Mock
    private TransaccionRepository transaccionRepository;
    @Mock
    private ProductService productService;
    @Mock
    private GestoPagoTxClient gestoPagoTxClient;
    @Mock
    private PasswordEncoder passwordEncoder;

    private CustomUserDetailsService customUserDetailsService;
    private JwtUtil jwtUtil;
    private TotpUtil totpUtil;
    private AuthServiceImpl authService;
    private UsuarioServiceImpl usuarioService;
    private CuentaServiceImpl cuentaService;
    private TransaccionServiceImpl transaccionService;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", TEST_SECRET);
        ReflectionTestUtils.setField(jwtUtil, "expiration", 3600000L);

        customUserDetailsService = new CustomUserDetailsService();
        ReflectionTestUtils.setField(customUserDetailsService, "usuarioRepository", usuarioRepository);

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

        usuarioService = new UsuarioServiceImpl();
        ReflectionTestUtils.setField(usuarioService, "usuarioRepository", usuarioRepository);
        ReflectionTestUtils.setField(usuarioService, "clienteRepository", clienteRepository);
        ReflectionTestUtils.setField(usuarioService, "passwordEncoder", passwordEncoder);
        ReflectionTestUtils.setField(usuarioService, "sesionUsuarioRepository", sesionUsuarioRepository);

        cuentaService = new CuentaServiceImpl();
        ReflectionTestUtils.setField(cuentaService, "cuentaRepository", cuentaRepository);
        ReflectionTestUtils.setField(cuentaService, "clienteRepository", clienteRepository);

        TransaccionHelperImpl helper = new TransaccionHelperImpl(cuentaRepository, transaccionRepository);
        transaccionService = new TransaccionServiceImpl(transaccionRepository, productService, gestoPagoTxClient, helper);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("1. AuthRequest NO expone ningún campo omitir2fa que permita evadir Google Authenticator")
    void authRequestNoTieneCampoOmitir2FA() {
        boolean existeBypass = Arrays.stream(AuthRequest.class.getDeclaredFields())
                .map(Field::getName)
                .anyMatch(name -> name.toLowerCase().contains("omitir") || name.toLowerCase().contains("skip"));
        assertFalse(existeBypass, "AuthRequest nunca debe aceptar banderas del cliente para omitir 2FA");
    }

    @Test
    @DisplayName("2. Recuperación 2FA rechaza intento con contraseña incorrecta y registra fallo para bloqueo")
    void recuperacion2FARechazaPasswordIncorrectaYCuentaIntento() {
        Usuario usuario = Usuario.builder()
                .id(1L)
                .correo("victima@empresa.com")
                .password("hashed_pw")
                .activo(true)
                .intentosFallidos(4)
                .build();

        Recuperar2FARequest request = new Recuperar2FARequest();
        request.setCorreo("victima@empresa.com");
        request.setPassword("PasswordIncorrecta!");
        request.setCodigoRecuperacion("ABCD1234");

        when(usuarioRepository.findByCorreo("victima@empresa.com")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("PasswordIncorrecta!", "hashed_pw")).thenReturn(false);

        assertThrows(BadCredentialsException.class, () -> authService.recuperarAcceso2FA(request));
        assertEquals(5, usuario.getIntentosFallidos());
        assertNotNull(usuario.getBloqueadoHasta(), "Debe bloquear la cuenta al 5to intento fallido en recuperación");
        verify(codigoRecuperacion2FARepository, never()).findByUsuarioIdAndUsadoFalse(any());
    }

    @Test
    @DisplayName("3. Confirmar TOTP valida código Google Authenticator vigente y marca totpConfirmado=true")
    void confirmarTotpMarcaConfirmadoYActualizaUltimoPaso() {
        String secreto = totpUtil.generarSecretoBase32();
        Usuario usuario = Usuario.builder()
                .id(1L)
                .correo("carlos@empresa.com")
                .totpSecret(secreto)
                .totpConfirmado(false)
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("carlos@empresa.com", "sess-1",
                        List.of(new SimpleGrantedAuthority("ROLE_USER")))
        );

        when(usuarioRepository.findByCorreo("carlos@empresa.com")).thenReturn(Optional.of(usuario));

        ConfirmarTotpRequest req = new ConfirmarTotpRequest();
        req.setCodigoOtp(totpUtil.generarCodigoActual(secreto));

        authService.confirmarTotp(req);

        assertTrue(Boolean.TRUE.equals(usuario.getTotpConfirmado()));
        assertNotNull(usuario.getUltimoPasoTotp());
        verify(usuarioRepository, times(1)).save(usuario);
    }

    @Test
    @DisplayName("4. JwtRequestFilter rechaza fail-closed cualquier JWT sin sessionId o con sesión revocada")
    void jwtFilterRechazaTokenSinSessionIdOSesionRevocada() throws Exception {
        JwtRequestFilter filter = new JwtRequestFilter();
        ReflectionTestUtils.setField(filter, "jwtUtil", jwtUtil);
        ReflectionTestUtils.setField(filter, "customUserDetailsService", customUserDetailsService);
        ReflectionTestUtils.setField(filter, "sesionUsuarioRepository", sesionUsuarioRepository);

        // Token firmado pero SIN claim sessionId
        String tokenSinSession = Jwts.builder()
                .setSubject("atacante@empresa.com")
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();

        MockHttpServletRequest req1 = new MockHttpServletRequest();
        req1.addHeader("Authorization", "Bearer " + tokenSinSession);
        FilterChain chain1 = mock(FilterChain.class);
        filter.doFilter(req1, new MockHttpServletResponse(), chain1);

        assertNull(SecurityContextHolder.getContext().getAuthentication(),
                "Un JWT sin sessionId nunca debe autenticar la petición");

        // Token con sessionId revocado en BD
        String tokenRevocado = jwtUtil.generateToken("carlos@empresa.com", "sess-cerrada", "ROLE_USER");
        SesionUsuario sesionInactiva = SesionUsuario.builder()
                .sessionId("sess-cerrada")
                .activa(false)
                .build();
        when(sesionUsuarioRepository.findBySessionId("sess-cerrada")).thenReturn(Optional.of(sesionInactiva));

        MockHttpServletRequest req2 = new MockHttpServletRequest();
        req2.addHeader("Authorization", "Bearer " + tokenRevocado);
        FilterChain chain2 = mock(FilterChain.class);
        filter.doFilter(req2, new MockHttpServletResponse(), chain2);

        assertNull(SecurityContextHolder.getContext().getAuthentication(),
                "Una sesión marcada como inactiva en servidor debe ser rechazada inmediatamente");

        // Token con sessionId activo y vigente sí autentica
        Usuario usuario = Usuario.builder()
                .id(1L)
                .correo("carlos@empresa.com")
                .password("hashed_pw")
                .rol("ROLE_USER")
                .activo(true)
                .build();
        String tokenValido = jwtUtil.generateToken("carlos@empresa.com", "sess-activa", "ROLE_USER");
        SesionUsuario sesionActiva = SesionUsuario.builder()
                .sessionId("sess-activa")
                .usuario(usuario)
                .activa(true)
                .fechaExpiracion(LocalDateTime.now().plusMinutes(30))
                .build();
        when(sesionUsuarioRepository.findBySessionId("sess-activa")).thenReturn(Optional.of(sesionActiva));
        when(usuarioRepository.findByCorreo("carlos@empresa.com")).thenReturn(Optional.of(usuario));

        MockHttpServletRequest req3 = new MockHttpServletRequest();
        req3.addHeader("Authorization", "Bearer " + tokenValido);
        filter.doFilter(req3, new MockHttpServletResponse(), mock(FilterChain.class));

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals("carlos@empresa.com", SecurityContextHolder.getContext().getAuthentication().getName());

        // Token válido pero de usuario bloqueado temporalmente debe ser rechazado
        SecurityContextHolder.clearContext();
        usuario.setBloqueadoHasta(LocalDateTime.now().plusMinutes(10));
        MockHttpServletRequest req4 = new MockHttpServletRequest();
        req4.addHeader("Authorization", "Bearer " + tokenValido);
        filter.doFilter(req4, new MockHttpServletResponse(), mock(FilterChain.class));
        assertNull(SecurityContextHolder.getContext().getAuthentication(),
                "Un usuario bloqueado temporalmente no debe poder seguir usando un JWT previo");
    }

    @Test
    @DisplayName("5. Registro público bloquea escalada de privilegios a ROLE_ADMIN y secuestro de clienteId")
    void registroPublicoBloqueaEscaladaRolYClienteId() {
        UsuarioCreateRequest reqAdmin = UsuarioCreateRequest.builder()
                .correo("intruso@empresa.com")
                .password("Password123!")
                .rol("ROLE_ADMIN")
                .build();

        when(usuarioRepository.findByCorreo("intruso@empresa.com")).thenReturn(Optional.empty());
        assertThrows(UnauthorizedAccessException.class, () -> usuarioService.crearUsuario(reqAdmin));

        UsuarioCreateRequest reqClienteAjeno = UsuarioCreateRequest.builder()
                .correo("intruso2@empresa.com")
                .password("Password123!")
                .clienteId(99L)
                .build();

        when(usuarioRepository.findByCorreo("intruso2@empresa.com")).thenReturn(Optional.empty());
        assertThrows(UnauthorizedAccessException.class, () -> usuarioService.crearUsuario(reqClienteAjeno));
    }

    @Test
    @DisplayName("6. Usuario normal NO puede auto-escalarse a ROLE_ADMIN mediante PUT /usuarios ni operar sin sesión")
    void actualizarUsuarioBloqueaAutoEscaladaYFailOpen() {
        Usuario usuario = Usuario.builder()
                .id(1L)
                .correo("carlos@empresa.com")
                .rol("ROLE_USER")
                .activo(true)
                .build();

        when(usuarioRepository.findByCorreo("carlos@empresa.com")).thenReturn(Optional.of(usuario));

        UsuarioUpdateRequest escalada = UsuarioUpdateRequest.builder()
                .correo("carlos@empresa.com")
                .rol("ROLE_ADMIN")
                .build();

        assertThrows(UnauthorizedAccessException.class,
                () -> usuarioService.actualizarUsuario(escalada, "carlos@empresa.com"));

        // Fail-closed cuando correoAutenticado es null
        UsuarioUpdateRequest sinAuth = UsuarioUpdateRequest.builder()
                .correo("carlos@empresa.com")
                .nuevoCorreo("otro@empresa.com")
                .build();
        assertThrows(UnauthorizedAccessException.class,
                () -> usuarioService.actualizarUsuario(sinAuth, null));
    }

    @Test
    @DisplayName("7. IDOR bloqueado en CuentaService: un usuario no puede consultar cuentas de otro cliente")
    void cuentaServiceBloqueaIdorDeOtroCliente() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("atacante@empresa.com", "sess-1",
                        List.of(new SimpleGrantedAuthority("ROLE_USER")))
        );

        Cliente victima = new Cliente();
        victima.setId(77L);
        victima.setCorreoElectronico("victima@empresa.com");

        Cuenta cuentaVictima = Cuenta.builder()
                .id(50L)
                .cliente(victima)
                .numeroCuenta("9999888877")
                .saldo(new BigDecimal("5000.00"))
                .estatus("ACTIVA")
                .build();

        when(clienteRepository.findById(77L)).thenReturn(Optional.of(victima));
        CuentaSearchRequest searchReq = new CuentaSearchRequest();
        searchReq.setClienteId(77L);
        assertThrows(UnauthorizedAccessException.class, () -> cuentaService.buscarCuentas(searchReq));

        when(cuentaRepository.findByNumeroCuenta("9999888877")).thenReturn(Optional.of(cuentaVictima));
        assertThrows(UnauthorizedAccessException.class, () -> cuentaService.consultarPorNumero("9999888877"));
    }

    @Test
    @DisplayName("8. TransaccionService bloquea IDOR sobre claveIdempotencia ajena y alteración de payload")
    void transaccionServiceBloqueaIdempotenciaAjenaYPayloadAlterado() {
        Cliente victima = new Cliente();
        victima.setId(1L);
        victima.setCorreoElectronico("victima@empresa.com");

        Cuenta cuentaVictima = Cuenta.builder()
                .id(10L)
                .cliente(victima)
                .numeroCuenta("1234567890")
                .saldo(new BigDecimal("500.00"))
                .estatus("ACTIVA")
                .build();

        Transaccion txVictima = Transaccion.builder()
                .id(500L)
                .folio("TX-VICTIMA-001")
                .claveIdempotencia("KEY-SHARED-1")
                .cuenta(cuentaVictima)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.EXITOSA)
                .build();

        // Caso A: Otro usuario intenta leer resultado enviando la clave de la víctima
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("atacante@empresa.com", "sess-2",
                        List.of(new SimpleGrantedAuthority("ROLE_USER")))
        );

        TransaccionRequest req = TransaccionRequest.builder()
                .claveIdempotencia("KEY-SHARED-1")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("KEY-SHARED-1")).thenReturn(Optional.of(txVictima));
        assertThrows(UnauthorizedAccessException.class, () -> transaccionService.procesarTransaccion(req));

        // Caso B: El mismo usuario reutiliza clave con monto diferente -> 409 Conflict
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("victima@empresa.com", "sess-1",
                        List.of(new SimpleGrantedAuthority("ROLE_USER")))
        );
        TransaccionRequest reqMontoAlterado = TransaccionRequest.builder()
                .claveIdempotencia("KEY-SHARED-1")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("250.00"))
                .referencia("4181234567")
                .build();

        assertThrows(DuplicateResourceException.class, () -> transaccionService.procesarTransaccion(reqMontoAlterado));
    }

    @Test
    @DisplayName("9. XmlSecurityUtils bloquea ataques XXE con DTD y acepta XML legítimo de GestoPago")
    void xmlSecurityUtilsBloqueaXXE() throws Exception {
        String payloadXxe = """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE foo [
                  <!ENTITY xxe SYSTEM "file:///etc/passwd">
                ]>
                <MENSAJE>
                  <CODIGO_MENSAJE>01</CODIGO_MENSAJE>
                  <MENSAJE>&xxe;</MENSAJE>
                  <NUM_AUTORIZACION>12345</NUM_AUTORIZACION>
                </MENSAJE>
                """;

        assertThrows(Exception.class,
                () -> XmlSecurityUtils.unmarshalSecure(payloadXxe, GestoPagoTxXmlResponse.class),
                "Debe rechazar cualquier XML que incluya declaraciones DOCTYPE / entidades externas XXE");

        String xmlValido = """
                <?xml version="1.0" encoding="UTF-8"?>
                <MENSAJE>
                  <CODIGO_MENSAJE>01</CODIGO_MENSAJE>
                  <MENSAJE>Transaccion Exitosa</MENSAJE>
                  <NUM_AUTORIZACION>998877</NUM_AUTORIZACION>
                </MENSAJE>
                """;
        GestoPagoTxXmlResponse parsed = XmlSecurityUtils.unmarshalSecure(xmlValido, GestoPagoTxXmlResponse.class);
        assertEquals("01", parsed.getCodigoMensaje());
        assertEquals("998877", parsed.getNumAutorizacion());
    }

    @Test
    @DisplayName("10. AuthRateLimitFilter bloquea exceso de peticiones a /auth/login con HTTP 429 y Retry-After")
    void authRateLimitFilterRetorna429AlSuperarUmbral() throws Exception {
        AuthRateLimitFilter filter = new AuthRateLimitFilter(new ObjectMapper().findAndRegisterModules());
        ReflectionTestUtils.setField(filter, "enabled", true);
        ReflectionTestUtils.setField(filter, "maxRequests", 2);
        ReflectionTestUtils.setField(filter, "windowSeconds", 60L);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/login");
            req.setRemoteAddr("192.168.1.50");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, mock(FilterChain.class));
            assertEquals(200, res.getStatus());
        }

        MockHttpServletRequest req3 = new MockHttpServletRequest("POST", "/auth/login");
        req3.setRemoteAddr("192.168.1.50");
        MockHttpServletResponse res3 = new MockHttpServletResponse();
        FilterChain blockedChain = mock(FilterChain.class);

        filter.doFilter(req3, res3, blockedChain);

        assertEquals(429, res3.getStatus());
        assertEquals("60", res3.getHeader("Retry-After"));
        verify(blockedChain, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("11. JwtUtil rechaza claves débiles (<32 bytes) y tokens sin sessionId")
    void jwtUtilRechazaSecretDebilYSessionIdVacio() {
        assertThrows(IllegalArgumentException.class,
                () -> jwtUtil.generateToken("carlos@empresa.com", "", "ROLE_USER"));

        JwtUtil weakJwt = new JwtUtil();
        ReflectionTestUtils.setField(weakJwt, "secret", "clave_corta");
        ReflectionTestUtils.setField(weakJwt, "expiration", 3600000L);
        assertThrows(IllegalStateException.class,
                () -> weakJwt.generateToken("carlos@empresa.com", "sess-1", "ROLE_USER"));
    }
}
