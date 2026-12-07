package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.common.ApiResponse;
import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.sf.CatalogoPaginadoResponse;
import com.proyecto.servicios.model.sf.ProductoCatalogoRequest;
import com.proyecto.servicios.model.sf.ProductoDetalleRequest;
import com.proyecto.servicios.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Product Controller", description = "Endpoints para consulta del catálogo de productos GestoPago")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/getProductList")
    @Operation(summary = "Obtener lista completa de productos del servicio externo")
    public ResponseEntity<ApiResponse<List<CatProductJsonDto>>> getProductListEndpoint() {
        List<CatProductJsonDto> productos = productService.getProductList();
        return ResponseEntity.ok(ApiResponse.success(productos, "Lista de productos obtenida exitosamente."));
    }

    @GetMapping("/products")
    @Operation(summary = "Obtener catálogo paginado de productos GestoPago (GET)")
    public ResponseEntity<ApiResponse<CatalogoPaginadoResponse>> getProductsPaginated() {
        CatalogoPaginadoResponse response = productService.consultarCatalogo(new ProductoCatalogoRequest());
        return ResponseEntity.ok(ApiResponse.success(response, "Catálogo de productos obtenido exitosamente."));
    }

    @PostMapping("/productos/catalogo")
    @Operation(summary = "Consultar catálogo paginado y filtrado de productos GestoPago")
    public ResponseEntity<ApiResponse<CatalogoPaginadoResponse>> consultarCatalogo(
            @Valid @RequestBody(required = false) ProductoCatalogoRequest request) {
        CatalogoPaginadoResponse response = productService.consultarCatalogo(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Catálogo de productos obtenido exitosamente."));
    }

    @PostMapping("/productos/detalle")
    @Operation(summary = "Consultar información detallada de un producto específico")
    public ResponseEntity<ApiResponse<CatProductJsonDto>> consultarDetalleProducto(
            @Valid @RequestBody ProductoDetalleRequest request) {
        CatProductJsonDto producto = productService.consultarDetalleProducto(request);
        return ResponseEntity.ok(ApiResponse.success(producto, "Detalle del producto obtenido exitosamente."));
    }
}
