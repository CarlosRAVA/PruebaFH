package com.proyecto.servicios.model.gestopago;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CatProductJsonDto {

    private String id;
    private String name;
    private ProductStatusEnum status;
    private String idServicio;
    private String servicio;
    private String idProducto;
    private String nombreProducto;
    private String descripcion;
    private BigDecimal precio;
    private String categoria;
    private String tipoFront;
    private String tipoReferencia;
    private String leyenda;
    private String imagenUrl;
    private Boolean disponible;

    public CatProductJsonDto() {
    }

    public CatProductJsonDto(String id, String name, ProductStatusEnum status) {
        this.id = id;
        this.name = name;
        this.status = status;
        this.idProducto = id;
        this.nombreProducto = name;
        this.disponible = status == ProductStatusEnum.ACTIVE;
    }

    @Builder
    public CatProductJsonDto(String id, String name, ProductStatusEnum status, String idServicio, String servicio,
                             String idProducto, String nombreProducto, String descripcion, BigDecimal precio,
                             String categoria, String tipoFront, String tipoReferencia, String leyenda,
                             String imagenUrl, Boolean disponible) {
        this.id = id;
        this.name = name;
        this.status = status;
        this.idServicio = idServicio;
        this.servicio = servicio;
        this.idProducto = idProducto;
        this.nombreProducto = nombreProducto;
        this.descripcion = descripcion;
        this.precio = precio;
        this.categoria = categoria;
        this.tipoFront = tipoFront;
        this.tipoReferencia = tipoReferencia;
        this.leyenda = leyenda;
        this.imagenUrl = imagenUrl;
        this.disponible = disponible;
    }
}
