package com.proyecto.servicios.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.exceptions.GlobalExceptionHandler;
import com.proyecto.servicios.exceptions.ResourceNotFoundException;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.ProductStatusEnum;
import com.proyecto.servicios.model.sf.CatalogoPaginadoResponse;
import com.proyecto.servicios.model.sf.ProductoCatalogoRequest;
import com.proyecto.servicios.model.sf.ProductoDetalleRequest;
import com.proyecto.servicios.service.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@DisplayName("ProductController - Catálogo paginado, búsqueda y detalle")
class ProductControllerTest {

    private MockMvc mockMvc;

    @Mock
    private ProductService productService;

    @InjectMocks
    private ProductController productController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(productController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /getProductList -> 200 OK con lista de productos")
    void getProductListRetorna200() throws Exception {
        CatProductJsonDto dto = CatProductJsonDto.builder()
                .id("14302")
                .name("ABIB 100")
                .status(ProductStatusEnum.ACTIVE)
                .idServicio("2284")
                .servicio("ABIB")
                .idProducto("14302")
                .nombreProducto("ABIB 100")
                .precio(new BigDecimal("100.00"))
                .categoria("Recargas y Telefonía")
                .disponible(true)
                .build();

        when(productService.getProductList()).thenReturn(List.of(dto));

        mockMvc.perform(get("/getProductList"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("14302"))
                .andExpect(jsonPath("$.data[0].categoria").value("Recargas y Telefonía"));
    }

    @Test
    @DisplayName("GET /products -> 200 OK con catálogo paginado de GestoPago")
    void getProductsPaginadoRetorna200() throws Exception {
        CatProductJsonDto dto = CatProductJsonDto.builder()
                .id("14302")
                .name("ABIB 100")
                .status(ProductStatusEnum.ACTIVE)
                .idServicio("2284")
                .servicio("ABIB")
                .idProducto("14302")
                .nombreProducto("ABIB 100")
                .precio(new BigDecimal("100.00"))
                .categoria("Recargas y Telefonía")
                .disponible(true)
                .build();

        CatalogoPaginadoResponse response = CatalogoPaginadoResponse.builder()
                .productos(List.of(dto))
                .categoriasDisponibles(List.of("Recargas y Telefonía"))
                .paginaActual(0)
                .tamanoPagina(12)
                .totalElementos(1)
                .totalPaginas(1)
                .tieneSiguiente(false)
                .tieneAnterior(false)
                .build();

        when(productService.consultarCatalogo(any())).thenReturn(response);

        mockMvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.productos[0].idProducto").value("14302"))
                .andExpect(jsonPath("$.data.totalElementos").value(1));
    }

    @Test
    @DisplayName("POST /productos/catalogo -> 200 OK con paginación y categorías")
    void consultarCatalogoRetorna200() throws Exception {
        ProductoCatalogoRequest request = new ProductoCatalogoRequest();
        request.setPage(0);
        request.setSize(10);
        request.setCategoria("Entretenimiento");

        CatProductJsonDto cine = CatProductJsonDto.builder()
                .id("5896")
                .name("Cinepolis 3D - IMAX (1 boleto)")
                .status(ProductStatusEnum.ACTIVE)
                .idServicio("151")
                .servicio("Cinepolis")
                .idProducto("5896")
                .nombreProducto("Cinepolis 3D - IMAX (1 boleto)")
                .precio(new BigDecimal("105.00"))
                .categoria("Entretenimiento")
                .disponible(true)
                .build();

        CatalogoPaginadoResponse response = CatalogoPaginadoResponse.builder()
                .productos(List.of(cine))
                .categoriasDisponibles(List.of("Entretenimiento", "Pago de Servicios", "Recargas y Telefonía"))
                .paginaActual(0)
                .tamanoPagina(10)
                .totalElementos(1)
                .totalPaginas(1)
                .tieneSiguiente(false)
                .tieneAnterior(false)
                .build();

        when(productService.consultarCatalogo(any())).thenReturn(response);

        mockMvc.perform(post("/productos/catalogo")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.productos[0].idProducto").value("5896"))
                .andExpect(jsonPath("$.data.totalElementos").value(1))
                .andExpect(jsonPath("$.data.categoriasDisponibles[0]").value("Entretenimiento"));
    }

    @Test
    @DisplayName("POST /productos/catalogo con parámetros inválidos -> 400 Bad Request")
    void consultarCatalogoInvalidoRetorna400() throws Exception {
        ProductoCatalogoRequest request = new ProductoCatalogoRequest();
        request.setPage(-1);
        request.setSize(0);

        mockMvc.perform(post("/productos/catalogo")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.page").exists())
                .andExpect(jsonPath("$.errors.size").exists());
    }

    @Test
    @DisplayName("POST /productos/detalle -> 200 OK")
    void consultarDetalleProductoRetorna200() throws Exception {
        ProductoDetalleRequest request = new ProductoDetalleRequest();
        request.setIdServicio("2284");
        request.setIdProducto("14302");

        CatProductJsonDto dto = CatProductJsonDto.builder()
                .id("14302")
                .name("ABIB 100")
                .status(ProductStatusEnum.ACTIVE)
                .idServicio("2284")
                .servicio("ABIB")
                .idProducto("14302")
                .nombreProducto("ABIB 100")
                .descripcion("Recarga ABIB $100")
                .precio(new BigDecimal("100.00"))
                .categoria("Recargas y Telefonía")
                .disponible(true)
                .build();

        when(productService.consultarDetalleProducto(any())).thenReturn(dto);

        mockMvc.perform(post("/productos/detalle")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.nombreProducto").value("ABIB 100"))
                .andExpect(jsonPath("$.data.precio").value(100.00));
    }

    @Test
    @DisplayName("POST /productos/detalle producto inexistente -> 404 Not Found")
    void consultarDetalleProductoNoEncontradoRetorna404() throws Exception {
        ProductoDetalleRequest request = new ProductoDetalleRequest();
        request.setIdProducto("99999");

        when(productService.consultarDetalleProducto(any()))
                .thenThrow(new ResourceNotFoundException("El producto con ID 99999 no se encontró en el catálogo de GestoPago."));

        mockMvc.perform(post("/productos/detalle")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }
}

