package com.proyecto.servicios.service;

import com.proyecto.servicios.client.GestoPagoTxClient;
import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.exceptions.*;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.gestopago.GestoPagoTxResult;
import com.proyecto.servicios.model.sf.ResultadoConciliacion;
import com.proyecto.servicios.model.sf.TransaccionConciliarRequest;
import com.proyecto.servicios.model.sf.TransaccionConsultaRequest;
import com.proyecto.servicios.model.sf.TransaccionRequest;
import com.proyecto.servicios.model.sf.TransaccionResponse;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.repositorys.sf.TransaccionRepository;
import com.proyecto.servicios.service.sf.Impl.TransaccionHelperImpl;
import com.proyecto.servicios.service.sf.Impl.TransaccionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TransaccionService - Reglas financieras, concurrencia, idempotencia y Gestopago")
class TransaccionServiceTest {

    @Mock
    private TransaccionRepository transaccionRepository;

    @Mock
    private CuentaRepository cuentaRepository;

    @Mock
    private ProductService productService;

    @Mock
    private GestoPagoTxClient gestoPagoTxClient;

    private TransaccionHelperImpl transaccionHelper;
    private TransaccionServiceImpl transaccionService;

    private Cuenta cuentaMock;
    private Cliente clienteMock;
    private CatProductXmlDto.ProductXmlItem productoMock;

    @BeforeEach
    void setUp() {
        transaccionHelper = new TransaccionHelperImpl(cuentaRepository, transaccionRepository);
        transaccionService = new TransaccionServiceImpl(transaccionRepository, productService, gestoPagoTxClient, transaccionHelper);

        clienteMock = new Cliente();
        clienteMock.setId(1L);
        clienteMock.setNombre("Carlos");
        clienteMock.setCorreoElectronico("carlos@empresa.com");

        cuentaMock = new Cuenta();
        cuentaMock.setId(10L);
        cuentaMock.setNumeroCuenta("1234567890");
        cuentaMock.setSaldo(new BigDecimal("500.00"));
        cuentaMock.setEstatus("ACTIVA");
        cuentaMock.setCliente(clienteMock);

        productoMock = new CatProductXmlDto.ProductXmlItem();
        productoMock.setIdServicio("2284");
        productoMock.setServicio("ABIB");
        productoMock.setIdProducto("14302");
        productoMock.setNombreProducto("ABIB 100");
        productoMock.setPrecio("100.0");

        // Autenticación de prueba
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("carlos@empresa.com", "pass",
                        List.of(new SimpleGrantedAuthority("ROLE_USER")))
        );
    }

    @Test
    @DisplayName("1. Transacción exitosa: débito confirmado y respuesta con número de autorización de Gestopago")
    void testProcesarTransaccionExitosa() {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-001")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-001")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));

        Transaccion txGuardada = Transaccion.builder()
                .id(100L)
                .folio("TX-20261030-001")
                .claveIdempotencia("IDEMP-001")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .nombreServicio("ABIB")
                .idProducto("14302")
                .nombreProducto("ABIB 100")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.PROCESANDO)
                .build();

        when(transaccionRepository.save(any(Transaccion.class))).thenReturn(txGuardada);
        when(transaccionRepository.findById(100L)).thenReturn(Optional.of(txGuardada));

        GestoPagoTxResult gpResult = GestoPagoTxResult.exitoso("AUT-998877", "00", "Operación exitosa");
        when(gestoPagoTxClient.enviarTransaccion(any(), any(), any(), any(), any())).thenReturn(gpResult);

        TransaccionResponse response = transaccionService.procesarTransaccion(request);

        assertNotNull(response);
        assertEquals(EstadoTransaccion.EXITOSA, response.getEstatus());
        assertEquals("AUT-998877", response.getNumAutorizacionProveedor());
        assertEquals(new BigDecimal("400.00"), cuentaMock.getSaldo(), "El saldo debe haber disminuido en 100.00");
    }

    @Test
    @DisplayName("2. Idempotencia: solicitud duplicada con clave completada devuelve resultado existente sin recargar")
    void testProcesarTransaccionIdempotenciaRetornaExistente() {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-COMPLETADA")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        Transaccion txExistente = Transaccion.builder()
                .id(50L)
                .folio("TX-PREVIA-001")
                .claveIdempotencia("IDEMP-COMPLETADA")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.EXITOSA)
                .numAutorizacionProveedor("AUT-PREVIA")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-COMPLETADA")).thenReturn(Optional.of(txExistente));

        TransaccionResponse response = transaccionService.procesarTransaccion(request);

        assertNotNull(response);
        assertEquals("TX-PREVIA-001", response.getFolio());
        assertEquals(EstadoTransaccion.EXITOSA, response.getEstatus());
        verify(gestoPagoTxClient, never()).enviarTransaccion(any(), any(), any(), any(), any());
        verify(cuentaRepository, never()).findByNumeroCuentaWithLock(any());
    }

    @Test
    @DisplayName("3. Idempotencia: clave duplicada en proceso o conciliación lanza DuplicateResourceException (409)")
    void testProcesarTransaccionIdempotenciaEnProcesoLanzaExcepcion() {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-EN-PROCESO")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        Transaccion txEnProceso = Transaccion.builder()
                .claveIdempotencia("IDEMP-EN-PROCESO")
                .estatus(EstadoTransaccion.EN_CONCILIACION)
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-EN-PROCESO")).thenReturn(Optional.of(txEnProceso));

        assertThrows(DuplicateResourceException.class, () -> transaccionService.procesarTransaccion(request));
    }

    @Test
    @DisplayName("4. Producto inexistente en catálogo lanza ResourceNotFoundException (404)")
    void testProcesarTransaccionProductoNoEncontrado() {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-002")
                .numeroCuenta("1234567890")
                .idServicio("9999")
                .idProducto("9999")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-002")).thenReturn(Optional.empty());
        when(productService.buscarProducto("9999", "9999")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> transaccionService.procesarTransaccion(request));
    }

    @Test
    @DisplayName("5. Monto manipulado que no coincide con catálogo lanza ValidationException (400)")
    void testProcesarTransaccionMontoManipulado() {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-003")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("80.00")) // Precio oficial es 100.00
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-003")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));

        assertThrows(ValidationException.class, () -> transaccionService.procesarTransaccion(request));
    }

    @Test
    @DisplayName("6. Saldo insuficiente en cuenta lanza BusinessException (422)")
    void testProcesarTransaccionSaldoInsuficiente() {
        cuentaMock.setSaldo(new BigDecimal("50.00")); // Saldo menor a los 100.00 solicitados

        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-004")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-004")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));

        assertThrows(BusinessException.class, () -> transaccionService.procesarTransaccion(request));
        assertEquals(new BigDecimal("50.00"), cuentaMock.getSaldo(), "El saldo no debe verse modificado");
    }

    @Test
    @DisplayName("7. Cuenta no activa lanza BusinessException (422)")
    void testProcesarTransaccionCuentaNoActiva() {
        cuentaMock.setEstatus("BLOQUEADA");

        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-005")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-005")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));

        assertThrows(BusinessException.class, () -> transaccionService.procesarTransaccion(request));
    }

    @Test
    @DisplayName("8. Usuario no autorizado para operar la cuenta lanza UnauthorizedAccessException (403)")
    void testProcesarTransaccionUsuarioNoAutorizado() {
        // Autenticado como otro usuario sin permisos
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("hacker@empresa.com", "pass",
                        List.of(new SimpleGrantedAuthority("ROLE_USER")))
        );

        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-006")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-006")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));

        assertThrows(UnauthorizedAccessException.class, () -> transaccionService.procesarTransaccion(request));
    }

    @Test
    @DisplayName("9. Rechazo definitivo de Gestopago (03 Carrier down): compensación y reembolso automático")
    void testProcesarTransaccionRechazoProveedorCompensaSaldo() {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-007")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-007")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));

        Transaccion txGuardada = Transaccion.builder()
                .id(101L)
                .folio("TX-RECHAZO-001")
                .claveIdempotencia("IDEMP-007")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.PROCESANDO)
                .build();

        when(transaccionRepository.save(any(Transaccion.class))).thenReturn(txGuardada);
        when(transaccionRepository.findById(101L)).thenReturn(Optional.of(txGuardada));

        // Rechazo del proveedor Gestopago
        GestoPagoTxResult gpRechazo = GestoPagoTxResult.fallido("03", "Por el momento el carrier no responde");
        when(gestoPagoTxClient.enviarTransaccion(any(), any(), any(), any(), any())).thenReturn(gpRechazo);

        assertThrows(BusinessException.class, () -> transaccionService.procesarTransaccion(request));

        // El saldo fue debitado y luego reembolsado -> Vuelve a ser 500.00
        assertEquals(new BigDecimal("500.00"), cuentaMock.getSaldo(), "El saldo debe haber sido reembolsado íntegramente");
        assertEquals(EstadoTransaccion.FALLIDA, txGuardada.getEstatus());
    }

    @Test
    @DisplayName("10. Timeout externo: NO se reembolsa apresuradamente, se retiene en EN_CONCILIACION")
    void testProcesarTransaccionTimeoutExternoRetieneEnConciliacion() {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-TIMEOUT")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-TIMEOUT")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));

        Transaccion txGuardada = Transaccion.builder()
                .id(102L)
                .folio("TX-TIMEOUT-001")
                .claveIdempotencia("IDEMP-TIMEOUT")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.PROCESANDO)
                .build();

        when(transaccionRepository.save(any(Transaccion.class))).thenReturn(txGuardada);
        when(transaccionRepository.findById(102L)).thenReturn(Optional.of(txGuardada));

        // Timeout simulado
        when(gestoPagoTxClient.enviarTransaccion(any(), any(), any(), any(), any()))
                .thenThrow(new ExternalServiceTimeoutException("Timeout al conectar con Gestopago"));

        assertThrows(ExternalServiceTimeoutException.class, () -> transaccionService.procesarTransaccion(request));

        // El saldo permanece debitado/retenido preventivamente (400.00)
        assertEquals(new BigDecimal("400.00"), cuentaMock.getSaldo(), "El saldo debe permanecer en reserva preventiva");
        assertEquals(EstadoTransaccion.EN_CONCILIACION, txGuardada.getEstatus(), "El estado debe ser EN_CONCILIACION");
    }

    @Test
    @DisplayName("11. Conciliación con resultado APROBADA confirma débito y pasa a CONCILIADA_EXITOSA")
    void testConciliarAprobada() {
        Transaccion txConciliable = Transaccion.builder()
                .id(105L)
                .folio("TX-CONCILIAR-01")
                .numeroCuenta("1234567890")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.EN_CONCILIACION)
                .build();

        when(transaccionRepository.findByFolio("TX-CONCILIAR-01")).thenReturn(Optional.of(txConciliable));
        when(transaccionRepository.save(any(Transaccion.class))).thenReturn(txConciliable);

        TransaccionConciliarRequest request = TransaccionConciliarRequest.builder()
                .folio("TX-CONCILIAR-01")
                .resultadoConfirmado(ResultadoConciliacion.APROBADA)
                .numAutorizacion("AUT-MANUAL-123")
                .motivo("Confirmado exitoso en portal de Gestopago")
                .build();

        TransaccionResponse response = transaccionService.conciliarTransaccion(request);

        assertNotNull(response);
        assertEquals(EstadoTransaccion.CONCILIADA_EXITOSA, txConciliable.getEstatus());
        verify(cuentaRepository, never()).findByNumeroCuentaWithLock(any());
    }

    @Test
    @DisplayName("12. Conciliación con resultado RECHAZADA reembolsa saldo y pasa a CONCILIADA_REEMBOLSADA")
    void testConciliarRechazadaReembolsa() {
        cuentaMock.setSaldo(new BigDecimal("400.00")); // Saldo retenido antes de conciliar

        Transaccion txConciliable = Transaccion.builder()
                .id(106L)
                .folio("TX-CONCILIAR-02")
                .numeroCuenta("1234567890")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.EN_CONCILIACION)
                .build();

        when(transaccionRepository.findByFolio("TX-CONCILIAR-02")).thenReturn(Optional.of(txConciliable));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));
        when(transaccionRepository.save(any(Transaccion.class))).thenReturn(txConciliable);

        TransaccionConciliarRequest request = TransaccionConciliarRequest.builder()
                .folio("TX-CONCILIAR-02")
                .resultadoConfirmado(ResultadoConciliacion.RECHAZADA)
                .motivo("Confirmado no procesado por soporte de Gestopago")
                .build();

        TransaccionResponse response = transaccionService.conciliarTransaccion(request);

        assertNotNull(response);
        assertEquals(EstadoTransaccion.CONCILIADA_REEMBOLSADA, txConciliable.getEstatus());
        assertEquals(new BigDecimal("500.00"), cuentaMock.getSaldo(), "El saldo retenido fue reembolsado al cliente");
    }

    @Test
    @DisplayName("13. Prevención de reintento ciego: bloquea nueva solicitud si hay una operación idéntica en EN_CONCILIACION")
    void testBloqueaReintentoCiegoConOperacionEnConciliacion() {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-NUEVA-CLAVE")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        Transaccion txPendiente = Transaccion.builder()
                .id(110L)
                .folio("TX-PENDIENTE-CONCILIAR")
                .claveIdempotencia("IDEMP-ANTERIOR")
                .numeroCuenta("1234567890")
                .estatus(EstadoTransaccion.EN_CONCILIACION)
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-NUEVA-CLAVE")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));
        when(transaccionRepository.findFirstByNumeroCuentaAndIdServicioAndIdProductoAndReferenciaAndMontoAndEstatusIn(
                eq("1234567890"), eq("2284"), eq("14302"), eq("4181234567"), eq(new BigDecimal("100.00")), any()))
                .thenReturn(Optional.of(txPendiente));

        assertThrows(DuplicateResourceException.class, () -> transaccionService.procesarTransaccion(request));
        assertEquals(new BigDecimal("500.00"), cuentaMock.getSaldo(), "No se debe volver a descontar el saldo");
        verify(gestoPagoTxClient, never()).enviarTransaccion(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("14. Cliente titular inactivo no puede ejecutar transacciones y lanza BusinessException (422)")
    void testClienteInactivoRechazado() {
        clienteMock.setActivo(false);

        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-CLIENTE-INACTIVO")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-CLIENTE-INACTIVO")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));

        assertThrows(BusinessException.class, () -> transaccionService.procesarTransaccion(request));
        assertEquals(new BigDecimal("500.00"), cuentaMock.getSaldo());
    }
}

