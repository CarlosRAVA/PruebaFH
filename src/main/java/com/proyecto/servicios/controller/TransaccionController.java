package com.proyecto.servicios.controller;

import com.proyecto.servicios.model.common.ApiResponse;
import com.proyecto.servicios.model.sf.HistorialComprasRequest;
import com.proyecto.servicios.model.sf.HistorialPaginadoResponse;
import com.proyecto.servicios.model.sf.TransaccionConciliarRequest;
import com.proyecto.servicios.model.sf.TransaccionConsultaRequest;
import com.proyecto.servicios.model.sf.TransaccionRequest;
import com.proyecto.servicios.model.sf.TransaccionResponse;
import com.proyecto.servicios.service.sf.TransaccionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/transacciones")
@Tag(name = "Transacciones Gestopago", description = "Endpoints seguros para procesamiento, consulta, historial y conciliacion de operaciones de pago")
public class TransaccionController {

    @Autowired
    private TransaccionService transaccionService;

    @PostMapping("/pagar")
    @Operation(summary = "Procesar pago o recarga en Gestopago",
            description = "Ejecuta el debito preventivo con bloqueo pesimista, valida catalogo y monto, e invoca Gestopago sendTx.do")
    public ResponseEntity<ApiResponse<TransaccionResponse>> procesarTransaccion(
            @Valid @RequestBody TransaccionRequest request) {
        TransaccionResponse response = transaccionService.procesarTransaccion(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Transaccion procesada y autorizada exitosamente por Gestopago."));
    }

    @PostMapping("/consultar")
    @Operation(summary = "Consultar estatus de transaccion",
            description = "Consulta el detalle y estatus de una transaccion mediante su folio o clave de idempotencia")
    public ResponseEntity<ApiResponse<TransaccionResponse>> consultarTransaccion(
            @Valid @RequestBody TransaccionConsultaRequest request) {
        TransaccionResponse response = transaccionService.consultarTransaccion(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Detalle de transaccion obtenido exitosamente."));
    }

    @PostMapping("/historial")
    @Operation(summary = "Consultar historial paginado de operaciones del usuario autenticado",
            description = "Retorna cronologicamente las transacciones aprobadas, rechazadas y en conciliacion asociadas al usuario autenticado")
    public ResponseEntity<ApiResponse<HistorialPaginadoResponse>> consultarHistorial(
            @Valid @RequestBody(required = false) HistorialComprasRequest request) {
        HistorialPaginadoResponse response = transaccionService.consultarHistorial(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Historial de compras obtenido exitosamente."));
    }

    @PostMapping("/conciliar")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Conciliar transaccion en timeout",
            description = "Permite a un administrador resolver una transaccion en estado EN_CONCILIACION confirmando el debito o reembolsando el saldo")
    public ResponseEntity<ApiResponse<TransaccionResponse>> conciliarTransaccion(
            @Valid @RequestBody TransaccionConciliarRequest request) {
        TransaccionResponse response = transaccionService.conciliarTransaccion(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Transaccion conciliada exitosamente."));
    }

    @PostMapping("/ticket/reenviar")
    @Operation(summary = "Reenviar ticket digital al correo del usuario",
            description = "Genera nuevamente el ticket HTML con la leyenda completa del producto y lo envia al correo del cliente")
    public ResponseEntity<ApiResponse<TransaccionResponse>> reenviarTicket(
            @Valid @RequestBody TransaccionConsultaRequest request) {
        TransaccionResponse response = transaccionService.reenviarTicket(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Ticket digital procesado para envio por correo."));
    }
}
