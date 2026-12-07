package com.proyecto.servicios.client;

import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.exceptions.ExternalServiceException;
import com.proyecto.servicios.model.gestopago.GestoPagoTxResult;
import com.proyecto.servicios.model.sf.TransaccionResponse;
import com.proyecto.servicios.service.GestoPagoTokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

@DisplayName("GestoPagoTxClientImpl - Parseo XML del carrier real y sanitización")
class GestoPagoTxClientImplTest {

    private final GestoPagoTxClientImpl client = new GestoPagoTxClientImpl(mock(GestoPagoTokenService.class));

    @Test
    @DisplayName("1. Parsea correctamente XML de autorización exitosa del carrier")
    void parseaAutorizacionExitosa() {
        String xml = "<AUTORIZACION><NUM_AUTORIZACION>123456</NUM_AUTORIZACION>"
                + "<CODIGO_MENSAJE>00</CODIGO_MENSAJE><MENSAJE>Transaccion aprobada</MENSAJE></AUTORIZACION>";

        GestoPagoTxResult result = client.parsearRespuesta(xml);

        assertTrue(result.isExitoso());
        assertEquals("123456", result.getNumAutorizacion());
        assertEquals("00", result.getCodigoMensaje());
        assertEquals("Transaccion aprobada", result.getMensaje());
    }

    @Test
    @DisplayName("2. Parsea correctamente XML de rechazo en AUTORIZACION (-1 / código 05)")
    void parseaRechazoEnAutorizacion() {
        String xml = "<AUTORIZACION><NUM_AUTORIZACION>-1</NUM_AUTORIZACION>"
                + "<CODIGO_MENSAJE>05</CODIGO_MENSAJE><MENSAJE>Fondos o IP rechazada</MENSAJE></AUTORIZACION>";

        GestoPagoTxResult result = client.parsearRespuesta(xml);

        assertFalse(result.isExitoso());
        assertNull(result.getNumAutorizacion());
        assertEquals("05", result.getCodigoMensaje());
        assertEquals("Fondos o IP rechazada", result.getMensaje());
    }

    @Test
    @DisplayName("3. Parsea rechazo/bloqueo de IP del carrier en formato <RESPONSE><MENSAJE><CODIGO>05</CODIGO><TEXTO>...</TEXTO>")
    void parseaRechazoIpBloqueadaCarrier() {
        String xml = "<RESPONSE><MENSAJE><CODIGO>05</CODIGO><TEXTO>IP no autorizada</TEXTO></MENSAJE></RESPONSE>";

        GestoPagoTxResult result = client.parsearRespuesta(xml);

        assertFalse(result.isExitoso());
        assertEquals("05", result.getCodigoMensaje());
        assertEquals("IP no autorizada", result.getMensaje());
    }

    @Test
    @DisplayName("4. Respuesta HTML o malformada sin etiquetas de GestoPago lanza ExternalServiceException con conciliación")
    void respuestaHtmlMalformadaRequiereConciliacion() {
        String html = "<html><body><h1>502 Bad Gateway</h1></body></html>";

        ExternalServiceException ex = assertThrows(ExternalServiceException.class, () -> client.parsearRespuesta(html));
        assertTrue(ex.isRequiereConciliacion());
    }

    @Test
    @DisplayName("5. TransaccionResponse sanitiza el mensaje legado de autorización simulada en modo pruebas")
    void sanitizaMensajeSimuladoLegadoEnTransaccionResponse() {
        Transaccion tx = Transaccion.builder()
                .folio("TX-LEGACY-01")
                .numeroCuenta("1234567890")
                .referencia("4181234567")
                .monto(new BigDecimal("50.00"))
                .estatus(EstadoTransaccion.EXITOSA)
                .mensajeProveedor("Autorización simulada en modo pruebas local (sin cobro real en proveedor externo)")
                .leyendaProducto("Conserva tu comprobante")
                .build();

        TransaccionResponse dto = new TransaccionResponse(tx);
        assertNull(dto.getMensaje());
        assertEquals("Conserva tu comprobante", dto.getLeyendaProducto());

        TransaccionResponse fromBuilder = TransaccionResponse.builder()
                .folio("TX-LEGACY-02")
                .estatus(EstadoTransaccion.EXITOSA)
                .mensaje("Autorización simulada en modo pruebas local (sin cobro real en proveedor externo)")
                .build();
        assertNull(fromBuilder.getMensaje());
    }
}
