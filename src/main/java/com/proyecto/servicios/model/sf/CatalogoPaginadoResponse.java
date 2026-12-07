package com.proyecto.servicios.model.sf;

import com.proyecto.servicios.model.gestopago.CatProductJsonDto;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
public class CatalogoPaginadoResponse {

    private List<CatProductJsonDto> productos;
    private List<String> categoriasDisponibles;
    private int paginaActual;
    private int tamanoPagina;
    private long totalElementos;
    private int totalPaginas;
    private boolean tieneSiguiente;
    private boolean tieneAnterior;

    public CatalogoPaginadoResponse() {
    }

    @Builder
    public CatalogoPaginadoResponse(List<CatProductJsonDto> productos, List<String> categoriasDisponibles,
                                    int paginaActual, int tamanoPagina, long totalElementos, int totalPaginas,
                                    boolean tieneSiguiente, boolean tieneAnterior) {
        this.productos = productos;
        this.categoriasDisponibles = categoriasDisponibles;
        this.paginaActual = paginaActual;
        this.tamanoPagina = tamanoPagina;
        this.totalElementos = totalElementos;
        this.totalPaginas = totalPaginas;
        this.tieneSiguiente = tieneSiguiente;
        this.tieneAnterior = tieneAnterior;
    }
}

