package com.proyecto.servicios.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.exceptions.*;
import com.proyecto.servicios.model.sf.*;
import com.proyecto.servicios.service.sf.TransaccionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@DisplayName("TransaccionController - Endpoints REST y Códigos HTTP")
class TransaccionControllerTest {

    private MockMvc mockMvc;

    @Mock
    private TransaccionService transaccionService;

    @InjectMocks
    private TransaccionController transaccionController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(transaccionController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /transacciones/pagar con datos válidos -> 200 OK")
    void testPagarValidoRetorna200() throws Exception {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("UUID-1234")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        TransaccionResponse responseDto = TransaccionResponse.builder()
                .folio("TX-20261030-001")
                .claveIdempotencia("UUID-1234")
                .numeroCuenta("******7890")
                .idServicio("2284")
                .nombreServicio("ABIB")
                .idProducto("14302")
                .nombreProducto("ABIB 100")
                .referencia("******4567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.EXITOSA)
                .numAutorizacionProveedor("AUT-123")
                .mensaje("Transacción autorizada")
                .fechaTransaccion(LocalDateTime.now())
                .build();

        when(transaccionService.procesarTransaccion(any(TransaccionRequest.class))).thenReturn(responseDto);

        mockMvc.perform(post("/transacciones/pagar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.folio").value("TX-20261030-001"))
                .andExpect(jsonPath("$.data.estatus").value("EXITOSA"))
                .andExpect(jsonPath("$.data.numAutorizacionProveedor").value("AUT-123"));
    }

    @Test
    @DisplayName("POST /transacciones/pagar con datos inválidos (monto negativo o campos vacíos) -> 400 Bad Request")
    void testPagarInvalidoRetorna400() throws Exception {
        TransaccionRequest requestInvalido = TransaccionRequest.builder()
                .claveIdempotencia("")
                .numeroCuenta("")
                .idServicio("")
                .idProducto("")
                .monto(new BigDecimal("-10.00"))
                .referencia("")
                .build();

        mockMvc.perform(post("/transacciones/pagar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(requestInvalido)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors.claveIdempotencia").exists())
                .andExpect(jsonPath("$.errors.monto").exists());
    }

    @Test
    @DisplayName("POST /transacciones/pagar sin autorización de cuenta -> 403 Forbidden")
    void testPagarSinPermisoRetorna403() throws Exception {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("UUID-1234")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionService.procesarTransaccion(any(TransaccionRequest.class)))
                .thenThrow(new UnauthorizedAccessException("No tiene autorización para operar esta cuenta."));

        mockMvc.perform(post("/transacciones/pagar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("POST /transacciones/pagar con producto inexistente en catálogo -> 404 Not Found")
    void testPagarProductoNoEncontradoRetorna404() throws Exception {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("UUID-1234")
                .numeroCuenta("1234567890")
                .idServicio("9999")
                .idProducto("9999")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionService.procesarTransaccion(any(TransaccionRequest.class)))
                .thenThrow(new ResourceNotFoundException("El producto no existe en el catálogo de Gestopago."));

        mockMvc.perform(post("/transacciones/pagar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("POST /transacciones/pagar con clave de idempotencia duplicada -> 409 Conflict")
    void testPagarIdempotenciaDuplicadaRetorna409() throws Exception {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("UUID-REPETIDO")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionService.procesarTransaccion(any(TransaccionRequest.class)))
                .thenThrow(new DuplicateResourceException("Transacción duplicada en proceso con la misma clave de idempotencia."));

        mockMvc.perform(post("/transacciones/pagar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("POST /transacciones/pagar con saldo insuficiente o rechazo carrier -> 422 Unprocessable Entity")
    void testPagarSaldoInsuficienteRetorna422() throws Exception {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("UUID-1234")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionService.procesarTransaccion(any(TransaccionRequest.class)))
                .thenThrow(new BusinessException("Saldo insuficiente en la cuenta."));

        mockMvc.perform(post("/transacciones/pagar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("POST /transacciones/pagar con timeout en proveedor Gestopago -> 504 Gateway Timeout (EN_CONCILIACION)")
    void testPagarTimeoutProveedorRetorna504() throws Exception {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("UUID-TIMEOUT")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        TransaccionResponse conciliaDto = TransaccionResponse.builder()
                .folio("TX-TIMEOUT-999")
                .estatus(EstadoTransaccion.EN_CONCILIACION)
                .build();

        when(transaccionService.procesarTransaccion(any(TransaccionRequest.class)))
                .thenThrow(new ExternalServiceTimeoutException(
                        "Tiempo de espera agotado al conectar con el proveedor Gestopago. Transacción retenida para conciliación.",
                        conciliaDto));

        mockMvc.perform(post("/transacciones/pagar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data.folio").value("TX-TIMEOUT-999"))
                .andExpect(jsonPath("$.data.estatus").value("EN_CONCILIACION"));
    }

    @Test
    @DisplayName("POST /transacciones/consultar por folio -> 200 OK")
    void testConsultarTransaccionRetorna200() throws Exception {
        TransaccionConsultaRequest request = TransaccionConsultaRequest.builder()
                .folio("TX-20261030-001")
                .build();

        TransaccionResponse responseDto = TransaccionResponse.builder()
                .folio("TX-20261030-001")
                .estatus(EstadoTransaccion.EXITOSA)
                .monto(new BigDecimal("100.00"))
                .build();

        when(transaccionService.consultarTransaccion(any())).thenReturn(responseDto);

        mockMvc.perform(post("/transacciones/consultar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.folio").value("TX-20261030-001"));
    }

    @Test
    @DisplayName("POST /transacciones/conciliar -> 200 OK")
    void testConciliarTransaccionRetorna200() throws Exception {
        TransaccionConciliarRequest request = TransaccionConciliarRequest.builder()
                .folio("TX-TIMEOUT-999")
                .resultadoConfirmado(ResultadoConciliacion.APROBADA)
                .numAutorizacion("AUT-MANUAL-01")
                .motivo("Verificado en portal Gestopago")
                .build();

        TransaccionResponse responseDto = TransaccionResponse.builder()
                .folio("TX-TIMEOUT-999")
                .estatus(EstadoTransaccion.CONCILIADA_EXITOSA)
                .numAutorizacionProveedor("AUT-MANUAL-01")
                .build();

        when(transaccionService.conciliarTransaccion(any())).thenReturn(responseDto);

        mockMvc.perform(post("/transacciones/conciliar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.estatus").value("CONCILIADA_EXITOSA"));
    }

    @Test
    @DisplayName("POST /transacciones/historial -> 200 OK con operaciones exitosas paginadas")
    void testConsultarHistorialRetorna200() throws Exception {
        HistorialComprasRequest request = new HistorialComprasRequest();
        request.setPage(0);
        request.setSize(10);

        TransaccionResponse op = TransaccionResponse.builder()
                .folio("TX-20261117-001")
                .numeroCuenta("1234567890")
                .nombreProducto("ABIB 100")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.EXITOSA)
                .numAutorizacionProveedor("AUT-999")
                .fechaTransaccion(LocalDateTime.now())
                .build();

        HistorialPaginadoResponse historial = HistorialPaginadoResponse.builder()
                .operaciones(List.of(op))
                .paginaActual(0)
                .tamanoPagina(10)
                .totalElementos(1)
                .totalPaginas(1)
                .tieneSiguiente(false)
                .tieneAnterior(false)
                .build();

        when(transaccionService.consultarHistorial(any())).thenReturn(historial);

        mockMvc.perform(post("/transacciones/historial")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.operaciones[0].folio").value("TX-20261117-001"))
                .andExpect(jsonPath("$.data.operaciones[0].estatus").value("EXITOSA"))
                .andExpect(jsonPath("$.data.totalElementos").value(1));
    }

    @Test
    @DisplayName("POST /transacciones/historial cuenta de otro usuario -> 403 Forbidden")
    void testConsultarHistorialOtroUsuarioRetorna403() throws Exception {
        HistorialComprasRequest request = new HistorialComprasRequest();
        request.setNumeroCuenta("9999999999");

        when(transaccionService.consultarHistorial(any()))
                .thenThrow(new UnauthorizedAccessException("No tiene autorización para consultar el historial de otra cuenta."));

        mockMvc.perform(post("/transacciones/historial")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }
}
