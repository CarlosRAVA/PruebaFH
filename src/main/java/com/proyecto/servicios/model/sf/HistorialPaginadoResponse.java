package com.proyecto.servicios.model.sf;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
public class HistorialPaginadoResponse {

    private List<TransaccionResponse> operaciones;
    private int paginaActual;
    private int tamanoPagina;
    private long totalElementos;
    private int totalPaginas;
    private boolean tieneSiguiente;
    private boolean tieneAnterior;

    public HistorialPaginadoResponse() {
    }

    @Builder
    public HistorialPaginadoResponse(List<TransaccionResponse> operaciones, int paginaActual, int tamanoPagina,
                                     long totalElementos, int totalPaginas, boolean tieneSiguiente,
                                     boolean tieneAnterior) {
        this.operaciones = operaciones;
        this.paginaActual = paginaActual;
        this.tamanoPagina = tamanoPagina;
        this.totalElementos = totalElementos;
        this.totalPaginas = totalPaginas;
        this.tieneSiguiente = tieneSiguiente;
        this.tieneAnterior = tieneAnterior;
    }
}

