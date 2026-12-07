package com.proyecto.servicios.config;

import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.util.GestoPagoCsvCatalogLoader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Inicializa automáticamente la colección {@code cat_products} en MongoDB
 * desde {@code classpath:data/gestopago_catalogo.csv} cuando está vacía.
 */
@Component
@Slf4j
public class CatalogoMongoSeeder implements ApplicationRunner {

    private final CatProductMongoRepository mongoRepository;

    public CatalogoMongoSeeder(CatProductMongoRepository mongoRepository) {
        this.mongoRepository = mongoRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            long existentes = mongoRepository.count();
            if (existentes == 0) {
                List<CatProductMongo> docs = GestoPagoCsvCatalogLoader.cargarComoDocumentosMongo();
                if (!docs.isEmpty()) {
                    mongoRepository.saveAll(docs);
                    log.info("Catálogo GestoPago inicializado automáticamente en MongoDB (cat_products) con {} productos desde CSV.", docs.size());
                }
            } else {
                log.info("Catálogo GestoPago ya presente en MongoDB (cat_products: {} productos).", existentes);
            }
        } catch (Exception e) {
            log.warn("MongoDB no disponible al iniciar ({}); el catálogo operará desde el respaldo CSV de 903 productos.", e.getMessage());
        }
    }
}
