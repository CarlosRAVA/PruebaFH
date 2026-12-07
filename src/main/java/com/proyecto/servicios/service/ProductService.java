package com.proyecto.servicios.service;

import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.sf.CatalogoPaginadoResponse;
import com.proyecto.servicios.model.sf.ProductoCatalogoRequest;
import com.proyecto.servicios.model.sf.ProductoDetalleRequest;

import java.util.List;
import java.util.Optional;

public interface ProductService {

    List<CatProductJsonDto> getProductList();

    void syncProductsToMongo();

    Optional<CatProductXmlDto.ProductXmlItem> buscarProducto(String idServicio, String idProducto);

    CatalogoPaginadoResponse consultarCatalogo(ProductoCatalogoRequest request);

    CatProductJsonDto consultarDetalleProducto(ProductoDetalleRequest request);
}
