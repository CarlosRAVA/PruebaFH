package com.proyecto.servicios.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.model.common.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Filtro de limitación de tasa (Rate Limiting) con ventana deslizante por IP
 * para proteger endpoints públicos críticos de autenticación, 2FA y registro
 * contra ataques de fuerza bruta, relleno de credenciales y enumeración.
 */
@Component
@Slf4j
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> PROTECTED_AUTH_PATHS = Set.of(
            "/auth/login",
            "/auth/2fa/verificar",
            "/auth/2fa/recuperar"
    );

    private static final Set<String> PROTECTED_SIGNUP_PATHS = Set.of(
            "/usuarios",
            "/clientes"
    );

    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Deque<Long>> requestWindows = new ConcurrentHashMap<>();

    @Value("${app.security.rate-limit.enabled:true}")
    private boolean enabled = true;

    @Value("${app.security.rate-limit.max-requests:20}")
    private int maxRequests = 20;

    @Value("${app.security.rate-limit.window-seconds:60}")
    private long windowSeconds = 60L;

    public AuthRateLimitFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        if (!enabled || !esRutaProtegida(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientKey = obtenerClaveCliente(request);
        long ahoraMs = System.currentTimeMillis();
        long ventanaMs = Math.max(1L, windowSeconds) * 1000L;

        if (!permitirSolicitud(clientKey, ahoraMs, ventanaMs)) {
            log.warn("Rate limit excedido para ruta {} desde clave={}", request.getRequestURI(), clientKey);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(windowSeconds));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            objectMapper.writeValue(
                    response.getWriter(),
                    ApiResponse.error("Demasiadas solicitudes de autenticación en poco tiempo. Espere unos segundos antes de reintentar.")
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    public boolean permitirSolicitud(String key, long ahoraMs, long ventanaMs) {
        Deque<Long> timestamps = requestWindows.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            long limite = ahoraMs - ventanaMs;
            while (!timestamps.isEmpty() && timestamps.peekFirst() < limite) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                return false;
            }
            timestamps.addLast(ahoraMs);
            return true;
        }
    }

    private boolean esRutaProtegida(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) {
            return false;
        }
        if (PROTECTED_AUTH_PATHS.contains(uri)) {
            return true;
        }
        return "POST".equalsIgnoreCase(request.getMethod()) && PROTECTED_SIGNUP_PATHS.contains(uri);
    }

    private String obtenerClaveCliente(HttpServletRequest request) {
        String ip = request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
        return ip + "|" + request.getRequestURI();
    }

    public void clearState() {
        requestWindows.clear();
    }
}
