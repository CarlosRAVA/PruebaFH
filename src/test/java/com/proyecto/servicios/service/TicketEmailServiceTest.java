package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.service.sf.Impl.TicketEmailServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("TicketEmailService - HTML de ticket con leyenda completa y envío resiliente")
class TicketEmailServiceTest {

    @Test
    @DisplayName("1. El HTML del ticket incluye folio, autorización, importe y la leyenda completa del producto")
    void htmlTicketIncluyeLeyendaCompletaYDatos() {
        TicketEmailServiceImpl service = new TicketEmailServiceImpl();

        Transaccion tx = Transaccion.builder()
                .folio("TX-20261207-ABC123")
                .numeroCuenta("1234567890")
                .nombreServicio("CFE")
                .nombreProducto("CFE Pago de Luz")
                .referencia("998877665544")
                .monto(new BigDecimal("450.50"))
                .estatus(EstadoTransaccion.EXITOSA)
                .numAutorizacionProveedor("AUT-778899")
                .leyendaProducto("Aplica en 24h habiles. Para aclaraciones llama al 071.")
                .fechaCreacion(LocalDateTime.of(2026, 12, 7, 10, 15, 0))
                .build();

        String html = service.construirHtmlTicket(tx);

        assertTrue(html.contains("TX-20261207-ABC123"));
        assertTrue(html.contains("CFE Pago de Luz"));
        assertTrue(html.contains("$450.50 MXN"));
        assertTrue(html.contains("AUT-778899"));
        assertTrue(html.contains("Leyenda e instrucciones del producto"));
        assertTrue(html.contains("Aplica en 24h habiles. Para aclaraciones llama al 071."));
    }

    @Test
    @DisplayName("2. Cuando SMTP/Webhook no están configurados, no lanza excepción y retorna false")
    void sinSmtpNoLanzaExcepcion() {
        TicketEmailServiceImpl service = new TicketEmailServiceImpl();
        Transaccion tx = Transaccion.builder()
                .folio("TX-DEV-1")
                .nombreServicio("ABIB")
                .nombreProducto("ABIB 100")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.EXITOSA)
                .leyendaProducto("Soporte al *787")
                .build();

        boolean enviado = assertDoesNotThrow(() -> service.enviarTicketTransaccion(tx, "carlos@empresa.com"));
        assertFalse(enviado);
    }

    @Test
    @DisplayName("3. El HTML del ticket de compra rechazada incluye motivo del rechazo, reembolso y leyenda completa")
    void htmlTicketRechazadoIncluyeMotivoYLeyenda() {
        TicketEmailServiceImpl service = new TicketEmailServiceImpl();

        Transaccion tx = Transaccion.builder()
                .folio("TX-REJ-100")
                .numeroCuenta("1234567890")
                .nombreServicio("Telcel")
                .nombreProducto("Recarga 100")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.FALLIDA)
                .motivoFallo("Número fuera de cobertura")
                .leyendaProducto("Soporte Telcel *264 las 24 horas.")
                .build();

        String html = service.construirHtmlTicket(tx);

        assertTrue(html.contains("RECHAZADA · SALDO REEMBOLSADO"));
        assertTrue(html.contains("Importe Reembolsado a tu Cuenta"));
        assertTrue(html.contains("Número fuera de cobertura"));
        assertTrue(html.contains("Soporte Telcel *264 las 24 horas."));
    }
}
