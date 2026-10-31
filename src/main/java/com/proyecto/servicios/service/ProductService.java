package com.proyecto.servicios.service;

import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;

import java.util.List;
import java.util.Optional;

public interface ProductService {
    List<CatProductJsonDto> getProductList();
    void syncProductsToMongo();
    Optional<CatProductXmlDto.ProductXmlItem> buscarProducto(String idServicio, String idProducto);
}
