package com.proyecto.servicios.service;

import com.proyecto.servicios.client.GestoPagoProductClient;
import com.proyecto.servicios.config.CatalogoMongoSeeder;
import com.proyecto.servicios.entity.mongo.CatProductMongo;
import com.proyecto.servicios.exceptions.ResourceNotFoundException;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.model.sf.CatalogoPaginadoResponse;
import com.proyecto.servicios.model.sf.ProductoCatalogoRequest;
import com.proyecto.servicios.model.sf.ProductoDetalleRequest;
import com.proyecto.servicios.repositorys.mongo.CatProductMongoRepository;
import com.proyecto.servicios.service.Impl.ProductServiceImpl;
import com.proyecto.servicios.util.GestoPagoCsvCatalogLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProductService - Caché TTL, paginación, filtros y catálogo de respaldo")
class ProductServiceTest {

    @Mock
    private CatProductMongoRepository mongoRepository;

    private AtomicInteger llamadasExternas;
    private AtomicBoolean simularFalloExterno;
    private ProductServiceImpl productService;

    @BeforeEach
    void setUp() {
        llamadasExternas = new AtomicInteger(0);
        simularFalloExterno = new AtomicBoolean(false);

        GestoPagoProductClient clientStub = new GestoPagoProductClient() {
            @Override
            public CatProductXmlDto getProductListXml() {
                llamadasExternas.incrementAndGet();
                if (simularFalloExterno.get()) {
                    throw new RuntimeException("Error de comunicación simulado con GestoPago");
                }
                return crearRespuestaXmlPrueba();
            }
        };

        productService = new ProductServiceImpl(clientStub, mongoRepository);
    }

    @Test
    @DisplayName("1. consultarCatalogo utiliza caché para evitar peticiones HTTP repetitivas a GestoPago")
    void consultarCatalogoUsaCache() {
        ProductoCatalogoRequest req1 = new ProductoCatalogoRequest();
        req1.setPage(0);
        req1.setSize(2);

        CatalogoPaginadoResponse pag1 = productService.consultarCatalogo(req1);
        assertEquals(2, pag1.getProductos().size());
        assertEquals(4L, pag1.getTotalElementos());
        assertEquals(2, pag1.getTotalPaginas());
        assertTrue(pag1.isTieneSiguiente());
        assertFalse(pag1.isTieneAnterior());
        assertEquals(1, llamadasExternas.get());

        ProductoCatalogoRequest req2 = new ProductoCatalogoRequest();
        req2.setPage(1);
        req2.setSize(2);

        CatalogoPaginadoResponse pag2 = productService.consultarCatalogo(req2);
        assertEquals(2, pag2.getProductos().size());
        assertFalse(pag2.isTieneSiguiente());
        assertTrue(pag2.isTieneAnterior());
        assertEquals(1, llamadasExternas.get());
    }

    @Test
    @DisplayName("2. consultarCatalogo filtra por categoría y texto de búsqueda")
    void consultarCatalogoFiltraPorCategoriaYBusqueda() {
        ProductoCatalogoRequest reqCategoria = new ProductoCatalogoRequest();
        reqCategoria.setCategoria("Entretenimiento");

        CatalogoPaginadoResponse respCategoria = productService.consultarCatalogo(reqCategoria);
        assertEquals(1, respCategoria.getProductos().size());
        assertEquals("Cinepolis", respCategoria.getProductos().get(0).getServicio());
        assertTrue(respCategoria.getCategoriasDisponibles().contains("Entretenimiento"));
        assertTrue(respCategoria.getCategoriasDisponibles().contains("Recargas y Telefonía"));

        ProductoCatalogoRequest reqBusqueda = new ProductoCatalogoRequest();
        reqBusqueda.setBusqueda("cfe");

        CatalogoPaginadoResponse respBusqueda = productService.consultarCatalogo(reqBusqueda);
        assertEquals(1, respBusqueda.getProductos().size());
        assertEquals("1001", respBusqueda.getProductos().get(0).getIdProducto());
        assertEquals(new BigDecimal("0.0"), respBusqueda.getProductos().get(0).getPrecio());
    }

    @Test
    @DisplayName("3. consultarDetalleProducto retorna detalle enriquecido o lanza 404 si no existe")
    void consultarDetalleProducto() {
        ProductoDetalleRequest req = new ProductoDetalleRequest();
        req.setIdServicio("2284");
        req.setIdProducto("14302");

        CatProductJsonDto detalle = productService.consultarDetalleProducto(req);
        assertEquals("14302", detalle.getIdProducto());
        assertEquals("ABIB 100", detalle.getNombreProducto());
        assertEquals(new BigDecimal("100.0"), detalle.getPrecio());
        assertEquals("Recargas y Telefonía", detalle.getCategoria());
        assertNotNull(detalle.getImagenUrl());
        assertTrue(detalle.getImagenUrl().startsWith("data:image/svg+xml;base64,"));
        assertTrue(Boolean.TRUE.equals(detalle.getDisponible()));

        ProductoDetalleRequest reqNoExiste = new ProductoDetalleRequest();
        reqNoExiste.setIdProducto("NO_EXISTE");
        assertThrows(ResourceNotFoundException.class, () -> productService.consultarDetalleProducto(reqNoExiste));
    }

    @Test
    @DisplayName("4. Cuando GestoPago falla, usa catálogo de respaldo sin bloquear el sistema")
    void fallaExternaUsaCatalogoRespaldo() {
        simularFalloExterno.set(true);

        CatalogoPaginadoResponse resp = productService.consultarCatalogo(new ProductoCatalogoRequest());
        assertFalse(resp.getProductos().isEmpty());
        assertTrue(resp.getProductos().stream().anyMatch(p -> "14302".equals(p.getIdProducto())));
    }

    @Test
    @DisplayName("5. forzarActualizacion=true omite el caché y vuelve a consultar GestoPago")
    void forzarActualizacionRefrescaCache() {
        productService.consultarCatalogo(new ProductoCatalogoRequest());
        assertEquals(1, llamadasExternas.get());

        ProductoCatalogoRequest reqForzado = new ProductoCatalogoRequest();
        reqForzado.setForzarActualizacion(true);
        productService.consultarCatalogo(reqForzado);
        assertEquals(2, llamadasExternas.get());
    }

    @Test
    @DisplayName("6. Lee y pagina catálogo completo directamente desde MongoDB cuando la colección ya tiene productos")
    void consultarCatalogoLeeDesdeMongoSinLlamarApiExterna() {
        CatProductMongo m1 = new CatProductMongo();
        m1.setId("mongo-1");
        m1.setProductId("5001");
        m1.setIdProducto("5001");
        m1.setIdServicio("2284");
        m1.setServicio("TELCEL");
        m1.setNombreProducto("Telcel Amigo 100");
        m1.setName("Telcel Amigo 100");
        m1.setPrecio("100.00");
        m1.setTipoFront("1");
        m1.setStatus(ProductStatusEnum.ACTIVE);

        CatProductMongo m2 = new CatProductMongo();
        m2.setId("mongo-2");
        m2.setProductId("5002");
        m2.setIdProducto("5002");
        m2.setIdServicio("100");
        m2.setServicio("CFE");
        m2.setNombreProducto("CFE Luz");
        m2.setName("CFE Luz");
        m2.setPrecio("0.00");
        m2.setTipoFront("2");
        m2.setStatus(ProductStatusEnum.ACTIVE);

        org.mockito.Mockito.when(mongoRepository.findAll()).thenReturn(List.of(m1, m2));

        ProductoCatalogoRequest req = new ProductoCatalogoRequest();
        req.setPage(0);
        req.setSize(1);
        CatalogoPaginadoResponse res = productService.consultarCatalogo(req);

        assertEquals(0, llamadasExternas.get(), "No debe llamar a GestoPago cuando MongoDB ya tiene el catálogo");
        assertEquals(2L, res.getTotalElementos());
        assertEquals(2, res.getTotalPaginas());
        assertEquals(1, res.getProductos().size());
        assertEquals("5001", res.getProductos().get(0).getIdProducto());
    }

    @Test
    @DisplayName("7. Carga los 903 productos reales del CSV en respaldo paginado y CatalogoMongoSeeder inicializa cat_products si está vacía")
    void cargaCatalogoCsvCompletoYSeederMongo() {
        simularFalloExterno.set(true);

        ProductoCatalogoRequest req = new ProductoCatalogoRequest();
        req.setPage(0);
        req.setSize(12);
        CatalogoPaginadoResponse res = productService.consultarCatalogo(req);

        assertEquals(903L, res.getTotalElementos());
        assertEquals(76, res.getTotalPaginas());
        assertEquals(12, res.getProductos().size());
        assertTrue(res.isTieneSiguiente());
        assertTrue(res.getCategoriasDisponibles().contains("Agua Potable"));
        assertTrue(res.getCategoriasDisponibles().contains("Recargas y Telefonía"));
        assertTrue(res.getCategoriasDisponibles().contains("Pago de Servicios"));
        assertTrue(res.getCategoriasDisponibles().contains("Entretenimiento"));
        assertTrue(res.getCategoriasDisponibles().contains("Tarjetas de Regalo y Software"));
        assertTrue(res.getCategoriasDisponibles().contains("Gobierno e Impuestos"));

        assertEquals(903, GestoPagoCsvCatalogLoader.cargarComoDocumentosMongo().size());

        org.mockito.Mockito.when(mongoRepository.count()).thenReturn(0L);
        CatalogoMongoSeeder seeder = new CatalogoMongoSeeder(mongoRepository);
        seeder.run(null);
        org.mockito.Mockito.verify(mongoRepository, org.mockito.Mockito.times(1))
                .saveAll(org.mockito.ArgumentMatchers.argThat(list -> {
                    int count = 0;
                    for (CatProductMongo ignored : list) {
                        count++;
                    }
                    return count == 903;
                }));

        org.mockito.Mockito.when(mongoRepository.count()).thenReturn(903L);
        seeder.run(null);
        org.mockito.Mockito.verify(mongoRepository, org.mockito.Mockito.times(1))
                .saveAll(org.mockito.ArgumentMatchers.anyList());
    }

    private CatProductXmlDto crearRespuestaXmlPrueba() {
        CatProductXmlDto.ProductXmlItem p1 = new CatProductXmlDto.ProductXmlItem();
        p1.setIdServicio("2284");
        p1.setServicio("ABIB");
        p1.setIdProducto("14302");
        p1.setNombreProducto("ABIB 100");
        p1.setPrecio("100.0");
        p1.setTipoFront("1");

        CatProductXmlDto.ProductXmlItem p2 = new CatProductXmlDto.ProductXmlItem();
        p2.setIdServicio("151");
        p2.setServicio("Cinepolis");
        p2.setIdProducto("5896");
        p2.setNombreProducto("Cinepolis 3D");
        p2.setPrecio("105.0");
        p2.setTipoFront("1");

        CatProductXmlDto.ProductXmlItem p3 = new CatProductXmlDto.ProductXmlItem();
        p3.setIdServicio("100");
        p3.setServicio("CFE");
        p3.setIdProducto("1001");
        p3.setNombreProducto("CFE Luz");
        p3.setPrecio("0.0");
        p3.setTipoFront("2");

        CatProductXmlDto.ProductXmlItem p4 = new CatProductXmlDto.ProductXmlItem();
        p4.setIdServicio("200");
        p4.setServicio("Telcel");
        p4.setIdProducto("2001");
        p4.setNombreProducto("Telcel 200");
        p4.setPrecio("200.0");
        p4.setTipoFront("1");

        CatProductXmlDto xml = new CatProductXmlDto();
        xml.setProducts(List.of(p1, p2, p3, p4));
        return xml;
    }
}

