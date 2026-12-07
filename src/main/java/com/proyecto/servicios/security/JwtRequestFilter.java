package com.proyecto.servicios.security;

import com.proyecto.servicios.entity.sf.SesionUsuario;
import com.proyecto.servicios.repositorys.sf.SesionUsuarioRepository;
import io.jsonwebtoken.ExpiredJwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;

@Component
public class JwtRequestFilter extends OncePerRequestFilter {

    @Autowired
    private CustomUserDetailsService customUserDetailsService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired(required = false)
    private SesionUsuarioRepository sesionUsuarioRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        final String requestTokenHeader = request.getHeader("Authorization");

        String username = null;
        String sessionId = null;
        String jwtToken = null;

        if (requestTokenHeader != null) {
            if (requestTokenHeader.startsWith("Bearer ")) {
                jwtToken = requestTokenHeader.substring(7).trim();
                try {
                    username = jwtUtil.getUsernameFromToken(jwtToken);
                    sessionId = jwtUtil.getSessionIdFromToken(jwtToken);
                } catch (IllegalArgumentException e) {
                    logger.warn("Unable to get JWT Token");
                } catch (ExpiredJwtException e) {
                    logger.warn("JWT Token has expired");
                } catch (Exception e) {
                    logger.warn("JWT Token issue: " + e.getMessage());
                }
            } else {
                logger.warn("JWT Token does not begin with Bearer String");
            }
        }

        if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            boolean sesionValida = validarSesionActivaEnServidor(username, sessionId);

            if (sesionValida) {
                try {
                    UserDetails userDetails = this.customUserDetailsService.loadUserByUsername(username);
                    if (jwtUtil.validateToken(jwtToken, userDetails.getUsername())) {
                        UsernamePasswordAuthenticationToken usernamePasswordAuthenticationToken =
                                new UsernamePasswordAuthenticationToken(userDetails, sessionId, userDetails.getAuthorities());
                        usernamePasswordAuthenticationToken
                                .setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(usernamePasswordAuthenticationToken);
                    }
                } catch (UsernameNotFoundException ex) {
                    logger.warn("Usuario rechazado por estado inactivo o bloqueado durante validación JWT.");
                }
            }
        }
        chain.doFilter(request, response);
    }

    private boolean validarSesionActivaEnServidor(String username, String sessionId) {
        if (sesionUsuarioRepository == null) {
            return sessionId != null && !sessionId.isBlank();
        }
        // Fail-closed: todo JWT debe contener un sessionId válido y activo en base de datos.
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        SesionUsuario sesion = sesionUsuarioRepository.findBySessionId(sessionId).orElse(null);
        if (sesion == null || !Boolean.TRUE.equals(sesion.getActiva())) {
            return false;
        }
        if (sesion.getUsuario() != null && sesion.getUsuario().getCorreo() != null
                && !sesion.getUsuario().getCorreo().equalsIgnoreCase(username)) {
            return false;
        }
        if (sesion.getFechaExpiracion() != null && sesion.getFechaExpiracion().isBefore(LocalDateTime.now())) {
            sesion.setActiva(false);
            sesion.setFechaCierre(LocalDateTime.now());
            sesion.setMotivoCierre("EXPIRADA");
            sesionUsuarioRepository.save(sesion);
            return false;
        }
        return true;
    }
}
