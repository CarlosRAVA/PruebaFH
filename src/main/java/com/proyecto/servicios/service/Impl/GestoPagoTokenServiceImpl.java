package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.client.GestoPagoAuthClient;
import com.proyecto.servicios.entity.gestopago.GestoPagoToken;
import com.proyecto.servicios.mapper.GestoPagoTokenMapper;
import com.proyecto.servicios.model.gestopago.GestoPagoAuthResponse;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoTokenRepository;
import com.proyecto.servicios.service.GestoPagoTokenService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
@Slf4j
public class GestoPagoTokenServiceImpl implements GestoPagoTokenService {

    private static final long MINUTOS_VIGENCIA_LOCAL = 50L;
    private static final long MINUTOS_ENFRIAMIENTO_FALLO = 5L;
    private static final long SEGUNDOS_ENFRIAMIENTO_FORZADO = 60L;

    private final GestoPagoAuthClient gestoPagoAuthClient;
    private final GestoPagoTokenRepository tokenRepository;
    private final GestoPagoTokenMapper tokenMapper;
    private final Object renovacionLock = new Object();

    private volatile LocalDateTime ultimoIntentoFallido;
    private volatile LocalDateTime ultimaRenovacionExitosa;

    @Value("${gestopago.auth.id-distribuidor}")
    private Integer idDistribuidor;

    @Value("${gestopago.auth.codigo-dispositivo}")
    private String codigoDispositivo;

    @Value("${gestopago.auth.password}")
    private String password;

    public GestoPagoTokenServiceImpl(GestoPagoAuthClient gestoPagoAuthClient,
                                     GestoPagoTokenRepository tokenRepository,
                                     GestoPagoTokenMapper tokenMapper) {
        this.gestoPagoAuthClient = gestoPagoAuthClient;
        this.tokenRepository = tokenRepository;
        this.tokenMapper = tokenMapper;
    }

    @Override
    @Scheduled(fixedRateString = "${gestopago.auth.refresh-rate-ms:3600000}", initialDelay = 0)
    public void renovarToken() {
        synchronized (renovacionLock) {
            LocalDateTime ahora = LocalDateTime.now();

            if (ultimoIntentoFallido != null && ultimoIntentoFallido.plusMinutes(MINUTOS_ENFRIAMIENTO_FALLO).isAfter(ahora)) {
                log.info("Enfriamiento activo tras fallo previo con GestoPago; omitiendo llamada de autenticación.");
                return;
            }

            Optional<GestoPagoToken> existenteOpt = tokenRepository
                    .findByIdDistribuidorAndCodigoDispositivo(idDistribuidor, codigoDispositivo);
            if (existenteOpt.isPresent()) {
                GestoPagoToken existente = existenteOpt.get();
                boolean tokenVigente = Boolean.TRUE.equals(existente.getActivo())
                        && existente.getToken() != null
                        && !existente.getToken().isBlank()
                        && existente.getFechaActualizacion() != null
                        && existente.getFechaActualizacion().isAfter(ahora.minusMinutes(MINUTOS_VIGENCIA_LOCAL));
                if (tokenVigente) {
                    log.info("Token GestoPago vigente encontrado en base de datos; omitiendo autenticación externa.");
                    return;
                }
            }

            ejecutarAutenticacionExterna(ahora);
        }
    }

    @Override
    public void forzarRenovacionToken() {
        synchronized (renovacionLock) {
            LocalDateTime ahora = LocalDateTime.now();
            if (ultimoIntentoFallido != null && ultimoIntentoFallido.plusMinutes(MINUTOS_ENFRIAMIENTO_FALLO).isAfter(ahora)) {
                log.info("Enfriamiento activo tras fallo previo con GestoPago; omitiendo renovación forzada.");
                return;
            }
            if (ultimaRenovacionExitosa != null && ultimaRenovacionExitosa.plusSeconds(SEGUNDOS_ENFRIAMIENTO_FORZADO).isAfter(ahora)) {
                log.info("Renovación reciente realizada hace menos de {} segundos; reutilizando token.", SEGUNDOS_ENFRIAMIENTO_FORZADO);
                return;
            }
            ejecutarAutenticacionExterna(ahora);
        }
    }

    @Override
    public Optional<GestoPagoToken> obtenerTokenActivo(Integer idDistribuidor, String codigoDispositivo) {
        return tokenRepository.findByIdDistribuidorAndCodigoDispositivo(idDistribuidor, codigoDispositivo);
    }

    private void ejecutarAutenticacionExterna(LocalDateTime ahora) {
        log.info("Renovando token GestoPago para distribuidor={}", idDistribuidor);
        try {
            GestoPagoAuthResponse response = gestoPagoAuthClient.authenticate(
                    idDistribuidor, codigoDispositivo, password);

            if (response == null || response.getToken() == null || response.getToken().isBlank()) {
                ultimoIntentoFallido = ahora;
                log.error("La respuesta de GestoPago no contiene token");
                return;
            }

            GestoPagoToken tokenEntity = tokenRepository
                    .findByIdDistribuidorAndCodigoDispositivo(idDistribuidor, codigoDispositivo)
                    .map(existing -> {
                        tokenMapper.updateEntity(response, existing);
                        existing.setActivo(true);
                        return existing;
                    })
                    .orElseGet(() -> {
                        GestoPagoToken nuevo = tokenMapper.toEntity(response);
                        nuevo.setIdDistribuidor(idDistribuidor);
                        nuevo.setCodigoDispositivo(codigoDispositivo);
                        nuevo.setActivo(true);
                        return nuevo;
                    });

            tokenRepository.save(tokenEntity);
            ultimoIntentoFallido = null;
            ultimaRenovacionExitosa = ahora;
            log.info("Token GestoPago renovado correctamente");
        } catch (Exception e) {
            ultimoIntentoFallido = ahora;
            log.error("Error al renovar token GestoPago (enfriamiento {} min activado): {}", MINUTOS_ENFRIAMIENTO_FALLO, e.getMessage());
        }
    }
}
