package com.proyecto.servicios.service.sf.Impl;

import com.proyecto.servicios.entity.sf.Codigo2FA;
import com.proyecto.servicios.entity.sf.CodigoRecuperacion2FA;
import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.entity.sf.SesionUsuario;
import com.proyecto.servicios.entity.sf.Usuario;
import com.proyecto.servicios.exceptions.ActiveSessionConflictException;
import com.proyecto.servicios.exceptions.BusinessException;
import com.proyecto.servicios.exceptions.ResourceNotFoundException;
import com.proyecto.servicios.exceptions.UnauthorizedAccessException;
import com.proyecto.servicios.model.sf.AuthRequest;
import com.proyecto.servicios.model.sf.AuthResponse;
import com.proyecto.servicios.model.sf.CerrarSesionRequest;
import com.proyecto.servicios.model.sf.ConfirmarTotpRequest;
import com.proyecto.servicios.model.sf.Recuperar2FARequest;
import com.proyecto.servicios.model.sf.SesionActivaResponse;
import com.proyecto.servicios.model.sf.TotpSetupResponse;
import com.proyecto.servicios.model.sf.Verificar2FARequest;
import com.proyecto.servicios.repositorys.sf.Codigo2FARepository;
import com.proyecto.servicios.repositorys.sf.CodigoRecuperacion2FARepository;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.repositorys.sf.SesionUsuarioRepository;
import com.proyecto.servicios.repositorys.sf.UsuarioRepository;
import com.proyecto.servicios.security.JwtUtil;
import com.proyecto.servicios.security.TotpUtil;
import com.proyecto.servicios.service.sf.AuthService;
import com.proyecto.servicios.service.sf.EmailOtpService;
import com.proyecto.servicios.util.DataMaskingUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class AuthServiceImpl implements AuthService {

    private static final int MAX_INTENTOS_LOGIN = 5;
    private static final int MINUTOS_BLOQUEO_LOGIN = 15;
    private static final int MAX_INTENTOS_2FA = 3;
    private static final int MINUTOS_EXPIRACION_2FA = 5;
    private static final int VENTANA_RATE_LIMIT_MINUTOS = 2;
    private static final int MAX_SOLICITUDES_2FA_VENTANA = 3;
    private static final int CANTIDAD_CODIGOS_RECUPERACION = 5;
    private static final String CARACTERES_RECUPERACION = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final String TOTP_ISSUER = "GestoPago";

    private final UsuarioRepository usuarioRepository;
    private final SesionUsuarioRepository sesionUsuarioRepository;
    private final Codigo2FARepository codigo2FARepository;
    private final CodigoRecuperacion2FARepository codigoRecuperacion2FARepository;
    private final CuentaRepository cuentaRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final TotpUtil totpUtil;
    private final SecureRandom secureRandom = new SecureRandom();
    private final Object sessionLock = new Object();

    @Value("${jwt.expiration:3600000}")
    private Long expiration = 3600000L;

    @Value("${app.mail.dev-return-otp:false}")
    private boolean devReturnOtp = false;

    @Autowired(required = false)
    private EmailOtpService emailOtpService;

    @Autowired
    public AuthServiceImpl(UsuarioRepository usuarioRepository,
                           SesionUsuarioRepository sesionUsuarioRepository,
                           Codigo2FARepository codigo2FARepository,
                           CodigoRecuperacion2FARepository codigoRecuperacion2FARepository,
                           CuentaRepository cuentaRepository,
                           PasswordEncoder passwordEncoder,
                           JwtUtil jwtUtil,
                           TotpUtil totpUtil) {
        this.usuarioRepository = usuarioRepository;
        this.sesionUsuarioRepository = sesionUsuarioRepository;
        this.codigo2FARepository = codigo2FARepository;
        this.codigoRecuperacion2FARepository = codigoRecuperacion2FARepository;
        this.cuentaRepository = cuentaRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.totpUtil = totpUtil;
    }

    @Override
    public AuthResponse login(AuthRequest request) {
        String correo = request.getCorreo().trim().toLowerCase();
        LocalDateTime ahora = LocalDateTime.now();

        Usuario usuario = usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new BadCredentialsException("Credenciales de autenticación inválidas."));

        validarUsuarioActivoYNoBloqueado(usuario, ahora);

        if (!passwordEncoder.matches(request.getPassword(), usuario.getPassword())) {
            registrarIntentoFallido(usuario, ahora);
            throw new BadCredentialsException("Credenciales de autenticación inválidas.");
        }

        limpiarIntentosFallidos(usuario);

        String plataforma = normalizarPlataforma(request.getPlataforma());
        String dispositivo = normalizarDispositivo(request.getDispositivo(), plataforma);
        boolean forzarCierre = Boolean.TRUE.equals(request.getForzarCierreSesionPrevia());

        // Verifica conflicto de sesión previa SIN destruir la sesión activa antes de validar Google Authenticator 2FA.
        verificarConflictoSesionPrevioA2FA(usuario, forzarCierre, ahora);

        long solicitudesRecientes = codigo2FARepository.countByUsuarioIdAndFechaCreacionAfter(
                usuario.getId(), ahora.minusMinutes(VENTANA_RATE_LIMIT_MINUTOS));
        if (solicitudesRecientes >= MAX_SOLICITUDES_2FA_VENTANA) {
            throw new BusinessException("Se ha superado el límite de solicitudes de verificación 2FA. Espere unos minutos antes de reintentar.");
        }

        String desafioId = UUID.randomUUID().toString();
        List<String> codigosRecuperacion = asegurarCodigosRecuperacion(usuario);

        if (esMetodoEmailOtp(request.getMetodo2fa())) {
            String codigoOtp = String.format("%06d", secureRandom.nextInt(1_000_000));
            String codigoHash = passwordEncoder.encode(codigoOtp);

            Codigo2FA desafioCorreo = Codigo2FA.builder()
                    .desafioId(desafioId)
                    .usuario(usuario)
                    .codigoHash(codigoHash)
                    .canal("EMAIL_OTP")
                    .plataforma(plataforma)
                    .dispositivo(dispositivo)
                    .intentosFallidos(0)
                    .usado(false)
                    .bloqueado(false)
                    .forzarCierreSesionPrevia(forzarCierre)
                    .fechaExpiracion(ahora.plusMinutes(MINUTOS_EXPIRACION_2FA))
                    .build();
            codigo2FARepository.save(desafioCorreo);

            boolean enviadoSmtp = emailOtpService != null
                    && emailOtpService.enviarCodigoOtp(usuario.getCorreo(), codigoOtp, plataforma, MINUTOS_EXPIRACION_2FA);

            log.info("Desafío OTP por correo generado para {} en plataforma {} (desafioId={}, smtp={})",
                    DataMaskingUtils.maskCorreo(usuario.getCorreo()), plataforma, desafioId, enviadoSmtp);

            return AuthResponse.builder()
                    .requiere2fa(true)
                    .desafioId(desafioId)
                    .metodo2fa("EMAIL_OTP")
                    .requiereConfigurarTotp(false)
                    .codigoOtpDemo((devReturnOtp && !enviadoSmtp) ? codigoOtp : null)
                    .codigosRecuperacionGenerados(codigosRecuperacion)
                    .plataforma(plataforma)
                    .correo(usuario.getCorreo())
                    .build();
        }

        if (usuario.getTotpSecret() == null || usuario.getTotpSecret().isBlank()) {
            usuario.setTotpSecret(totpUtil.generarSecretoBase32());
            usuario.setTotpConfirmado(false);
            usuarioRepository.save(usuario);
        }

        Codigo2FA desafio = Codigo2FA.builder()
                .desafioId(desafioId)
                .usuario(usuario)
                .codigoHash("TOTP_CHALLENGE")
                .canal("TOTP")
                .plataforma(plataforma)
                .dispositivo(dispositivo)
                .intentosFallidos(0)
                .usado(false)
                .bloqueado(false)
                .forzarCierreSesionPrevia(forzarCierre)
                .fechaExpiracion(ahora.plusMinutes(MINUTOS_EXPIRACION_2FA))
                .build();
        codigo2FARepository.save(desafio);

        boolean requiereConfigurarTotp = !Boolean.TRUE.equals(usuario.getTotpConfirmado());
        String secretVisible = requiereConfigurarTotp ? usuario.getTotpSecret() : null;
        String otpAuthUrl = requiereConfigurarTotp
                ? totpUtil.generarOtpAuthUrl(usuario.getCorreo(), TOTP_ISSUER, usuario.getTotpSecret())
                : null;

        log.info("Desafío TOTP Google Authenticator generado para {} en plataforma {} (desafioId={})",
                DataMaskingUtils.maskCorreo(usuario.getCorreo()), plataforma, desafioId);

        return AuthResponse.builder()
                .requiere2fa(true)
                .desafioId(desafioId)
                .metodo2fa("TOTP")
                .requiereConfigurarTotp(requiereConfigurarTotp)
                .totpSecret(secretVisible)
                .otpAuthUrl(otpAuthUrl)
                .codigosRecuperacionGenerados(codigosRecuperacion)
                .plataforma(plataforma)
                .correo(usuario.getCorreo())
                .build();
    }

    @Override
    public AuthResponse verificar2FA(Verificar2FARequest request) {
        LocalDateTime ahora = LocalDateTime.now();
        Codigo2FA desafio = codigo2FARepository.findByDesafioId(request.getDesafioId().trim())
                .orElseThrow(() -> new ResourceNotFoundException("El desafío de verificación 2FA no existe."));

        if (Boolean.TRUE.equals(desafio.getUsado())) {
            throw new BusinessException("Este desafío de verificación ya fue utilizado.");
        }

        if (Boolean.TRUE.equals(desafio.getBloqueado())
                || (desafio.getIntentosFallidos() != null && desafio.getIntentosFallidos() >= MAX_INTENTOS_2FA)) {
            throw new BusinessException("El desafío 2FA fue bloqueado por exceder el máximo de intentos fallidos.");
        }

        if (desafio.getFechaExpiracion() != null && desafio.getFechaExpiracion().isBefore(ahora)) {
            throw new BadCredentialsException("El desafío de verificación ha expirado. Inicie sesión nuevamente.");
        }

        Usuario usuario = desafio.getUsuario();
        validarUsuarioActivoYNoBloqueado(usuario, ahora);

        if ("EMAIL_OTP".equalsIgnoreCase(desafio.getCanal())) {
            boolean codigoValido = passwordEncoder.matches(request.getCodigoOtp().trim(), desafio.getCodigoHash());
            if (!codigoValido) {
                registrarFalloDesafio(desafio, "El código OTP enviado a su correo es incorrecto.",
                        "Código OTP incorrecto. Se alcanzó el límite máximo de intentos y el desafío fue bloqueado.");
            }
        } else {
            if (usuario.getTotpSecret() == null || usuario.getTotpSecret().isBlank()) {
                throw new BusinessException("El usuario no cuenta con una clave de Google Authenticator configurada.");
            }

            Long pasoValido = totpUtil.verificarCodigoYObtenerPaso(
                    usuario.getTotpSecret(),
                    request.getCodigoOtp().trim(),
                    Instant.now().getEpochSecond()
            );

            if (pasoValido == null) {
                registrarFalloDesafio(desafio, "El código de Google Authenticator es incorrecto.",
                        "Código de Google Authenticator incorrecto. Se alcanzó el límite máximo de intentos y el desafío fue bloqueado.");
            }

            if (usuario.getUltimoPasoTotp() != null && pasoValido <= usuario.getUltimoPasoTotp()) {
                throw new BusinessException("Este código temporal de Google Authenticator ya fue utilizado. Espere al siguiente código de 30 segundos.");
            }

            usuario.setUltimoPasoTotp(pasoValido);
            usuario.setTotpConfirmado(true);
            usuarioRepository.save(usuario);
        }

        desafio.setUsado(true);
        desafio.setFechaUso(ahora);
        codigo2FARepository.save(desafio);

        boolean forzarCierre = Boolean.TRUE.equals(request.getForzarCierreSesionPrevia())
                || Boolean.TRUE.equals(desafio.getForzarCierreSesionPrevia());

        synchronized (sessionLock) {
            manejarSesionesActivas(usuario, forzarCierre, ahora);
            return emitirSesionYRespuesta(usuario, desafio.getPlataforma(), desafio.getDispositivo(), null);
        }
    }

    @Override
    public AuthResponse recuperarAcceso2FA(Recuperar2FARequest request) {
        String correo = request.getCorreo().trim().toLowerCase();
        LocalDateTime ahora = LocalDateTime.now();

        Usuario usuario = usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new BadCredentialsException("Los datos de recuperación son inválidos."));

        validarUsuarioActivoYNoBloqueado(usuario, ahora);

        if (request.getPassword() == null || !passwordEncoder.matches(request.getPassword(), usuario.getPassword())) {
            registrarIntentoFallido(usuario, ahora);
            throw new BadCredentialsException("Los datos de recuperación son inválidos.");
        }

        List<CodigoRecuperacion2FA> disponibles = codigoRecuperacion2FARepository.findByUsuarioIdAndUsadoFalse(usuario.getId());
        String codigoIngresado = request.getCodigoRecuperacion().trim().toUpperCase();
        CodigoRecuperacion2FA coincidente = null;

        if (disponibles != null) {
            for (CodigoRecuperacion2FA item : disponibles) {
                if (passwordEncoder.matches(codigoIngresado, item.getCodigoHash())) {
                    coincidente = item;
                    break;
                }
            }
        }

        if (coincidente == null) {
            registrarIntentoFallido(usuario, ahora);
            throw new BadCredentialsException("Los datos de recuperación son inválidos o el código ya fue utilizado.");
        }

        limpiarIntentosFallidos(usuario);

        coincidente.setUsado(true);
        coincidente.setFechaUso(ahora);
        codigoRecuperacion2FARepository.save(coincidente);

        String plataforma = normalizarPlataforma(request.getPlataforma());
        String dispositivo = normalizarDispositivo(request.getDispositivo(), plataforma);

        synchronized (sessionLock) {
            manejarSesionesActivas(usuario, Boolean.TRUE.equals(request.getForzarCierreSesionPrevia()), ahora);
            log.info("Acceso recuperado mediante contraseña + código de respaldo para {}", DataMaskingUtils.maskCorreo(usuario.getCorreo()));
            return emitirSesionYRespuesta(usuario, plataforma, dispositivo, null);
        }
    }

    @Override
    @Transactional
    public void logout(CerrarSesionRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            throw new UnauthorizedAccessException("No hay una sesión autenticada activa.");
        }

        String correo = auth.getName().trim().toLowerCase();
        String sessionIdFromAuth = (auth.getCredentials() instanceof String) ? (String) auth.getCredentials() : null;
        String sessionIdTarget = (request != null && request.getSessionId() != null && !request.getSessionId().isBlank())
                ? request.getSessionId().trim()
                : sessionIdFromAuth;
        String motivo = (request != null && request.getMotivo() != null && !request.getMotivo().isBlank())
                ? request.getMotivo().trim()
                : "LOGOUT_USUARIO";
        LocalDateTime ahora = LocalDateTime.now();

        if (sessionIdTarget != null && !sessionIdTarget.isBlank()) {
            SesionUsuario sesion = sesionUsuarioRepository.findBySessionId(sessionIdTarget)
                    .orElseThrow(() -> new ResourceNotFoundException("La sesión especificada no existe."));
            if (sesion.getUsuario() != null && !sesion.getUsuario().getCorreo().equalsIgnoreCase(correo)) {
                throw new UnauthorizedAccessException("No tiene autorización para cerrar esta sesión.");
            }
            sesion.setActiva(false);
            sesion.setFechaCierre(ahora);
            sesion.setMotivoCierre(motivo);
            sesionUsuarioRepository.save(sesion);
            return;
        }

        Usuario usuario = usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
        List<SesionUsuario> activas = sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(usuario.getId());
        for (SesionUsuario s : activas) {
            s.setActiva(false);
            s.setFechaCierre(ahora);
            s.setMotivoCierre(motivo);
            sesionUsuarioRepository.save(s);
        }
    }

    @Override
    public SesionActivaResponse obtenerSesionActual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            throw new UnauthorizedAccessException("No hay una sesión autenticada activa.");
        }

        String correo = auth.getName().trim().toLowerCase();
        String sessionIdFromAuth = (auth.getCredentials() instanceof String) ? (String) auth.getCredentials() : null;
        SesionUsuario sesion = null;

        if (sessionIdFromAuth != null && !sessionIdFromAuth.isBlank()) {
            sesion = sesionUsuarioRepository.findBySessionId(sessionIdFromAuth).orElse(null);
        } else {
            Usuario usuario = usuarioRepository.findByCorreo(correo)
                    .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
            List<SesionUsuario> activas = sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(usuario.getId());
            if (activas != null && !activas.isEmpty()) {
                sesion = activas.get(0);
            }
        }

        if (sesion == null || !Boolean.TRUE.equals(sesion.getActiva())) {
            throw new UnauthorizedAccessException("La sesión actual no se encuentra activa o ha expirado.");
        }

        return SesionActivaResponse.builder()
                .sessionId(sesion.getSessionId())
                .correo(correo)
                .plataforma(sesion.getPlataforma())
                .dispositivo(sesion.getDispositivo())
                .activa(sesion.getActiva())
                .fechaInicio(sesion.getFechaInicio())
                .fechaExpiracion(sesion.getFechaExpiracion())
                .build();
    }

    @Override
    @Transactional
    public List<String> regenerarCodigosRecuperacion() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            throw new UnauthorizedAccessException("Se requiere autenticación para regenerar los códigos de recuperación.");
        }

        Usuario usuario = usuarioRepository.findByCorreo(auth.getName().trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));

        codigoRecuperacion2FARepository.deleteByUsuarioId(usuario.getId());
        return generarYGuardarCodigosRecuperacion(usuario);
    }

    @Override
    @Transactional
    public TotpSetupResponse configurarTotp() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            throw new UnauthorizedAccessException("Se requiere autenticación para configurar Google Authenticator.");
        }

        Usuario usuario = usuarioRepository.findByCorreo(auth.getName().trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));

        String nuevoSecreto = totpUtil.generarSecretoBase32();
        usuario.setTotpSecret(nuevoSecreto);
        usuario.setTotpConfirmado(false);
        usuario.setUltimoPasoTotp(null);
        usuarioRepository.save(usuario);

        codigoRecuperacion2FARepository.deleteByUsuarioId(usuario.getId());
        List<String> codigos = generarYGuardarCodigosRecuperacion(usuario);

        log.info("Secreto TOTP de Google Authenticator rotado para {}", DataMaskingUtils.maskCorreo(usuario.getCorreo()));

        return TotpSetupResponse.builder()
                .correo(usuario.getCorreo())
                .totpSecret(nuevoSecreto)
                .otpAuthUrl(totpUtil.generarOtpAuthUrl(usuario.getCorreo(), TOTP_ISSUER, nuevoSecreto))
                .codigosRecuperacion(codigos)
                .build();
    }

    @Override
    @Transactional
    public void confirmarTotp(ConfirmarTotpRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            throw new UnauthorizedAccessException("Se requiere autenticación para confirmar Google Authenticator.");
        }

        Usuario usuario = usuarioRepository.findByCorreo(auth.getName().trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));

        if (usuario.getTotpSecret() == null || usuario.getTotpSecret().isBlank()) {
            throw new BusinessException("No existe una clave de Google Authenticator pendiente de confirmación.");
        }

        Long pasoValido = totpUtil.verificarCodigoYObtenerPaso(
                usuario.getTotpSecret(),
                request.getCodigoOtp().trim(),
                Instant.now().getEpochSecond()
        );
        if (pasoValido == null) {
            throw new BadCredentialsException("El código de Google Authenticator es incorrecto.");
        }
        if (usuario.getUltimoPasoTotp() != null && pasoValido <= usuario.getUltimoPasoTotp()) {
            throw new BusinessException("Este código temporal ya fue utilizado. Espere al siguiente código de 30 segundos.");
        }

        usuario.setUltimoPasoTotp(pasoValido);
        usuario.setTotpConfirmado(true);
        usuarioRepository.save(usuario);
        log.info("Google Authenticator confirmado exitosamente para {}", DataMaskingUtils.maskCorreo(usuario.getCorreo()));
    }

    private void registrarIntentoFallido(Usuario usuario, LocalDateTime ahora) {
        int nuevosIntentos = (usuario.getIntentosFallidos() != null ? usuario.getIntentosFallidos() : 0) + 1;
        usuario.setIntentosFallidos(nuevosIntentos);
        if (nuevosIntentos >= MAX_INTENTOS_LOGIN) {
            usuario.setBloqueadoHasta(ahora.plusMinutes(MINUTOS_BLOQUEO_LOGIN));
            log.warn("Cuenta bloqueada temporalmente {} minutos por exceso de intentos fallidos: {}",
                    MINUTOS_BLOQUEO_LOGIN, DataMaskingUtils.maskCorreo(usuario.getCorreo()));
        }
        usuarioRepository.save(usuario);
    }

    private void limpiarIntentosFallidos(Usuario usuario) {
        if ((usuario.getIntentosFallidos() != null && usuario.getIntentosFallidos() > 0)
                || usuario.getBloqueadoHasta() != null) {
            usuario.setIntentosFallidos(0);
            usuario.setBloqueadoHasta(null);
            usuarioRepository.save(usuario);
        }
    }

    private void validarUsuarioActivoYNoBloqueado(Usuario usuario, LocalDateTime ahora) {
        if (Boolean.FALSE.equals(usuario.getActivo())) {
            throw new UnauthorizedAccessException("El usuario se encuentra inactivo. Contacte al administrador del sistema.");
        }
        if (usuario.getBloqueadoHasta() != null) {
            if (usuario.getBloqueadoHasta().isAfter(ahora)) {
                throw new BusinessException("La cuenta se encuentra bloqueada temporalmente por múltiples intentos fallidos. Intente más tarde.");
            }
            usuario.setBloqueadoHasta(null);
            usuario.setIntentosFallidos(0);
            usuarioRepository.save(usuario);
        }
    }

    private void verificarConflictoSesionPrevioA2FA(Usuario usuario, boolean forzarCierreSesionPrevia, LocalDateTime ahora) {
        List<SesionUsuario> vigentes = obtenerSesionesVigentesYExpirarVencidas(usuario, ahora);
        if (vigentes.isEmpty() || forzarCierreSesionPrevia) {
            return;
        }
        lanzarConflictoSesionActiva(usuario, vigentes.get(0));
    }

    private void manejarSesionesActivas(Usuario usuario, boolean forzarCierreSesionPrevia, LocalDateTime ahora) {
        List<SesionUsuario> vigentes = obtenerSesionesVigentesYExpirarVencidas(usuario, ahora);
        if (vigentes.isEmpty()) {
            return;
        }

        if (forzarCierreSesionPrevia) {
            for (SesionUsuario sesion : vigentes) {
                sesion.setActiva(false);
                sesion.setFechaCierre(ahora);
                sesion.setMotivoCierre("REEMPLAZADA_POR_NUEVO_ACCESO");
                sesionUsuarioRepository.save(sesion);
            }
            return;
        }

        lanzarConflictoSesionActiva(usuario, vigentes.get(0));
    }

    private List<SesionUsuario> obtenerSesionesVigentesYExpirarVencidas(Usuario usuario, LocalDateTime ahora) {
        List<SesionUsuario> activas = sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(usuario.getId());
        if (activas == null || activas.isEmpty()) {
            return List.of();
        }

        List<SesionUsuario> vigentes = new ArrayList<>();
        for (SesionUsuario sesion : activas) {
            if (sesion.getFechaExpiracion() != null && sesion.getFechaExpiracion().isBefore(ahora)) {
                sesion.setActiva(false);
                sesion.setFechaCierre(ahora);
                sesion.setMotivoCierre("EXPIRADA");
                sesionUsuarioRepository.save(sesion);
            } else {
                vigentes.add(sesion);
            }
        }
        return vigentes;
    }

    private void lanzarConflictoSesionActiva(Usuario usuario, SesionUsuario principal) {
        SesionActivaResponse conflicto = SesionActivaResponse.builder()
                .sessionId(principal.getSessionId())
                .correo(usuario.getCorreo())
                .plataforma(principal.getPlataforma())
                .dispositivo(principal.getDispositivo())
                .activa(true)
                .fechaInicio(principal.getFechaInicio())
                .fechaExpiracion(principal.getFechaExpiracion())
                .build();

        throw new ActiveSessionConflictException(
                "Ya existe una sesión activa en la plataforma " + principal.getPlataforma() + ". Finalice la sesión anterior para continuar.",
                conflicto
        );
    }

    private AuthResponse emitirSesionYRespuesta(Usuario usuario, String plataforma, String dispositivo,
                                                List<String> codigosRecuperacion) {
        LocalDateTime ahora = LocalDateTime.now();
        String sessionId = UUID.randomUUID().toString();
        long expMs = expiration != null ? expiration : 3600000L;

        SesionUsuario sesion = SesionUsuario.builder()
                .usuario(usuario)
                .sessionId(sessionId)
                .plataforma(plataforma)
                .dispositivo(dispositivo)
                .activa(true)
                .fechaExpiracion(ahora.plusSeconds(expMs / 1000))
                .build();
        sesionUsuarioRepository.save(sesion);

        String rol = (usuario.getRol() != null && !usuario.getRol().isBlank()) ? usuario.getRol() : "ROLE_USER";
        String token = jwtUtil.generateToken(usuario.getCorreo(), sessionId, rol);

        Long clienteId = usuario.getCliente() != null ? usuario.getCliente().getId() : null;
        String numeroCuenta = null;
        if (clienteId != null) {
            List<Cuenta> cuentas = cuentaRepository.findByClienteId(clienteId);
            if (cuentas != null && !cuentas.isEmpty()) {
                numeroCuenta = cuentas.stream()
                        .filter(c -> "ACTIVA".equalsIgnoreCase(c.getEstatus()))
                        .map(Cuenta::getNumeroCuenta)
                        .findFirst()
                        .orElse(cuentas.get(0).getNumeroCuenta());
            }
        }

        return AuthResponse.builder()
                .token(token)
                .tipoToken("Bearer")
                .expiraEn(expMs)
                .requiere2fa(false)
                .codigosRecuperacionGenerados(codigosRecuperacion)
                .sessionId(sessionId)
                .plataforma(plataforma)
                .correo(usuario.getCorreo())
                .rol(rol)
                .clienteId(clienteId)
                .numeroCuenta(numeroCuenta)
                .build();
    }

    private List<String> asegurarCodigosRecuperacion(Usuario usuario) {
        List<CodigoRecuperacion2FA> existentes = codigoRecuperacion2FARepository.findByUsuarioIdAndUsadoFalse(usuario.getId());
        if (existentes != null && !existentes.isEmpty()) {
            return null;
        }
        return generarYGuardarCodigosRecuperacion(usuario);
    }

    private List<String> generarYGuardarCodigosRecuperacion(Usuario usuario) {
        List<String> planos = new ArrayList<>();
        for (int i = 0; i < CANTIDAD_CODIGOS_RECUPERACION; i++) {
            String codigo = generarCodigoRecuperacionPlain();
            planos.add(codigo);
            CodigoRecuperacion2FA entidad = CodigoRecuperacion2FA.builder()
                    .usuario(usuario)
                    .codigoHash(passwordEncoder.encode(codigo))
                    .usado(false)
                    .build();
            codigoRecuperacion2FARepository.save(entidad);
        }
        return planos;
    }

    private String generarCodigoRecuperacionPlain() {
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            int idx = secureRandom.nextInt(CARACTERES_RECUPERACION.length());
            sb.append(CARACTERES_RECUPERACION.charAt(idx));
        }
        return sb.toString();
    }

    private void registrarFalloDesafio(Codigo2FA desafio, String mensajeError, String mensajeBloqueo) {
        int intentos = (desafio.getIntentosFallidos() != null ? desafio.getIntentosFallidos() : 0) + 1;
        desafio.setIntentosFallidos(intentos);
        if (intentos >= MAX_INTENTOS_2FA) {
            desafio.setBloqueado(true);
        }
        codigo2FARepository.save(desafio);
        if (Boolean.TRUE.equals(desafio.getBloqueado())) {
            throw new BusinessException(mensajeBloqueo);
        }
        throw new BadCredentialsException(mensajeError);
    }

    private boolean esMetodoEmailOtp(String metodo2fa) {
        if (metodo2fa == null || metodo2fa.isBlank()) {
            return false;
        }
        String norm = metodo2fa.trim().toUpperCase();
        return "EMAIL".equals(norm) || "EMAIL_OTP".equals(norm)
                || "CORREO".equals(norm) || "CORREO_OTP".equals(norm);
    }

    private String normalizarPlataforma(String plataforma) {
        if (plataforma == null || plataforma.isBlank()) {
            return "WEB";
        }
        return plataforma.trim().toUpperCase();
    }

    private String normalizarDispositivo(String dispositivo, String plataformaNormalizada) {
        if (dispositivo == null || dispositivo.isBlank()) {
            return plataformaNormalizada;
        }
        return dispositivo.trim();
    }
}
