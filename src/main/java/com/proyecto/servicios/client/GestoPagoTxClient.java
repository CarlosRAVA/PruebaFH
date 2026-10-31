package com.proyecto.servicios.client;

import com.proyecto.servicios.model.gestopago.GestoPagoTxResult;

import java.math.BigDecimal;

public interface GestoPagoTxClient {

    GestoPagoTxResult enviarTransaccion(String idServicio, String idProducto, BigDecimal monto,
                                        String referencia, String folio);
}
