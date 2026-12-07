package com.proyecto.servicios.service.sf;

import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.gestopago.GestoPagoTxResult;
import com.proyecto.servicios.model.sf.ResultadoConciliacion;
import com.proyecto.servicios.model.sf.TransaccionRequest;

public interface TransaccionHelper {

    Transaccion debitarYCrearTransaccion(TransaccionRequest request, CatProductXmlDto.ProductXmlItem producto, String correoAutenticado, boolean esAdmin);

    Transaccion confirmarTransaccionExitosa(Long transaccionId, GestoPagoTxResult resultado);

    Transaccion revertirPorRechazoProveedor(Long transaccionId, String codigoError, String mensajeError);

    Transaccion marcarEnConciliacion(Long transaccionId, String motivoTimeout);

    Transaccion conciliar(String folio, ResultadoConciliacion resultado, String numAutorizacion, String motivo);

    Transaccion registrarEnvioTicket(Long transaccionId, String leyendaFallback, String correoDestino, boolean enviado);
}

