package com.proyecto.servicios.config;

import org.springframework.boot.autoconfigure.mongo.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

/**
 * Configura timeouts cortos de conexión y selección de servidor para MongoDB,
 * evitando bloqueos de 30s cuando el entorno (ej. Render sin Atlas) opera con
 * el respaldo en memoria / CSV de 903 productos.
 */
@Configuration
public class MongoTimeoutConfig {

    @Bean
    public MongoClientSettingsBuilderCustomizer mongoFastTimeoutCustomizer() {
        return builder -> builder
                .applyToClusterSettings(cluster -> cluster.serverSelectionTimeout(2, TimeUnit.SECONDS))
                .applyToSocketSettings(socket -> socket
                        .connectTimeout(2, TimeUnit.SECONDS)
                        .readTimeout(3, TimeUnit.SECONDS));
    }
}
