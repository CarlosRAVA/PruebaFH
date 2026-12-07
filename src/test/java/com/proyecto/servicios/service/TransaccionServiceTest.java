package com.proyecto.servicios.service;

import com.proyecto.servicios.client.GestoPagoTxClient;
import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.exceptions.*;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.gestopago.GestoPagoTxResult;
import com.proyecto.servicios.model.sf.HistorialComprasRequest;
import com.proyecto.servicios.model.sf.HistorialPaginadoResponse;
import com.proyecto.servicios.model.sf.ResultadoConciliacion;
import com.proyecto.servicios.model.sf.TransaccionConciliarRequest;
import com.proyecto.servicios.model.sf.TransaccionRequest;
import com.proyecto.servicios.model.sf.TransaccionResponse;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.repositorys.sf.TransaccionRepository;
import com.proyecto.servicios.service.ProductService;
import com.proyecto.servicios.service.sf.TicketEmailService;
import com.proyecto.servicios.service.sf.Impl.TransaccionHelperImpl;
import com.proyecto.servicios.service.sf.Impl.TransaccionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TransaccionService - Reglas financieras, concurrencia, idempotencia, historial y Gestopago")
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
                .monto(new BigDecimal("80.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-003")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));

        assertThrows(ValidationException.class, () -> transaccionService.procesarTransaccion(request));
    }

    @Test
    @DisplayName("6. Saldo insuficiente en cuenta lanza BusinessException (422)")
    void testProcesarTransaccionSaldoInsuficiente() {
        cuentaMock.setSaldo(new BigDecimal("50.00"));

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

        GestoPagoTxResult gpRechazo = GestoPagoTxResult.fallido("03", "Por el momento el carrier no responde");
        when(gestoPagoTxClient.enviarTransaccion(any(), any(), any(), any(), any())).thenReturn(gpRechazo);

        assertThrows(BusinessException.class, () -> transaccionService.procesarTransaccion(request));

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

        when(gestoPagoTxClient.enviarTransaccion(any(), any(), any(), any(), any()))
                .thenThrow(new ExternalServiceTimeoutException("Timeout al conectar con Gestopago"));

        assertThrows(ExternalServiceTimeoutException.class, () -> transaccionService.procesarTransaccion(request));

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

        when(transaccionRepository.findByFolioWithLock("TX-CONCILIAR-01")).thenReturn(Optional.of(txConciliable));
        when(transaccionRepository.save(any(Transaccion.class))).thenReturn(txConciliable);

        TransaccionConciliarRequest request = TransaccionConciliarRequest.builder()
                .folio("TX-CONCILIAR-01")
                .resultadoConfirmado(ResultadoConciliacion.APROBADA)
                .numAutorizacion("AUT-MANUAL-123")
                .motivo("Confirmado exitoso en portal Gestopago")
                .build();

        TransaccionResponse response = transaccionService.conciliarTransaccion(request);

        assertNotNull(response);
        assertEquals(EstadoTransaccion.CONCILIADA_EXITOSA, txConciliable.getEstatus());
        verify(cuentaRepository, never()).findByNumeroCuentaWithLock(any());
    }

    @Test
    @DisplayName("12. Conciliación con resultado RECHAZADA reembolsa saldo y pasa a CONCILIADA_REEMBOLSADA")
    void testConciliarRechazadaReembolsa() {
        cuentaMock.setSaldo(new BigDecimal("400.00"));

        Transaccion txConciliable = Transaccion.builder()
                .id(106L)
                .folio("TX-CONCILIAR-02")
                .numeroCuenta("1234567890")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.EN_CONCILIACION)
                .build();

        when(transaccionRepository.findByFolioWithLock("TX-CONCILIAR-02")).thenReturn(Optional.of(txConciliable));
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

    @Test
    @DisplayName("15. Historial retorna operaciones exitosas y rechazadas del usuario autenticado con paginación")
    void testConsultarHistorialUsuarioAutenticado() {
        Transaccion txExitosa = Transaccion.builder()
                .id(200L)
                .folio("TX-HIST-001")
                .claveIdempotencia("IDEMP-HIST-1")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .nombreServicio("ABIB")
                .idProducto("14302")
                .nombreProducto("ABIB 100")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.EXITOSA)
                .numAutorizacionProveedor("AUT-HIST-1")
                .fechaCreacion(LocalDateTime.now())
                .build();

        Transaccion txRechazada = Transaccion.builder()
                .id(201L)
                .folio("TX-HIST-002")
                .claveIdempotencia("IDEMP-HIST-2")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .nombreServicio("ABIB")
                .idProducto("14302")
                .nombreProducto("ABIB 100")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.FALLIDA)
                .motivoFallo("Rechazado por carrier")
                .leyendaProducto("Soporte ABIB *787")
                .fechaCreacion(LocalDateTime.now())
                .build();

        Page<Transaccion> pageMock = new PageImpl<>(List.of(txExitosa, txRechazada), PageRequest.of(0, 10), 2);

        when(transaccionRepository.findByCuentaClienteCorreoElectronicoIgnoreCaseAndEstatusInOrderByFechaCreacionDesc(
                eq("carlos@empresa.com"),
                eq(List.of(EstadoTransaccion.EXITOSA, EstadoTransaccion.CONCILIADA_EXITOSA,
                        EstadoTransaccion.FALLIDA, EstadoTransaccion.CONCILIADA_REEMBOLSADA,
                        EstadoTransaccion.EN_CONCILIACION)),
                any()))
                .thenReturn(pageMock);

        HistorialComprasRequest request = new HistorialComprasRequest();
        request.setPage(0);
        request.setSize(10);

        HistorialPaginadoResponse response = transaccionService.consultarHistorial(request);

        assertEquals(2, response.getOperaciones().size());
        assertEquals("TX-HIST-001", response.getOperaciones().get(0).getFolio());
        assertEquals("******7890", response.getOperaciones().get(0).getNumeroCuenta());
        assertEquals(EstadoTransaccion.EXITOSA, response.getOperaciones().get(0).getEstatus());
        assertEquals(EstadoTransaccion.FALLIDA, response.getOperaciones().get(1).getEstatus());
        assertEquals(2L, response.getTotalElementos());
    }

    @Test
    @DisplayName("16. Historial bloquea acceso si se intenta consultar cuenta perteneciente a otro usuario")
    void testConsultarHistorialBloqueaCuentaAjena() {
        Cliente otroCliente = new Cliente();
        otroCliente.setId(99L);
        otroCliente.setCorreoElectronico("otro@empresa.com");

        Cuenta otraCuenta = new Cuenta();
        otraCuenta.setId(99L);
        otraCuenta.setNumeroCuenta("9999999999");
        otraCuenta.setCliente(otroCliente);

        Transaccion txAjena = Transaccion.builder()
                .id(300L)
                .folio("TX-AJENA-001")
                .cuenta(otraCuenta)
                .numeroCuenta("9999999999")
                .estatus(EstadoTransaccion.EXITOSA)
                .build();

        Page<Transaccion> pageAjena = new PageImpl<>(List.of(txAjena), PageRequest.of(0, 10), 1);

        when(transaccionRepository.findByNumeroCuentaAndEstatusInOrderByFechaCreacionDesc(
                eq("9999999999"),
                eq(List.of(EstadoTransaccion.EXITOSA, EstadoTransaccion.CONCILIADA_EXITOSA,
                        EstadoTransaccion.FALLIDA, EstadoTransaccion.CONCILIADA_REEMBOLSADA,
                        EstadoTransaccion.EN_CONCILIACION)),
                any()))
                .thenReturn(pageAjena);

        HistorialComprasRequest request = new HistorialComprasRequest();
        request.setNumeroCuenta("9999999999");

        assertThrows(UnauthorizedAccessException.class, () -> transaccionService.consultarHistorial(request));
    }

    @Test
    @DisplayName("17. Error 502 / respuesta ambigua tras enviar a Gestopago pasa a EN_CONCILIACION y devuelve folio")
    void testErrorPostEnvioPasaAConciliacionConFolio() {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-502")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-502")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));

        Transaccion txGuardada = Transaccion.builder()
                .id(120L)
                .folio("TX-AMBIGUO-502")
                .claveIdempotencia("IDEMP-502")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.PROCESANDO)
                .build();

        when(transaccionRepository.save(any(Transaccion.class))).thenReturn(txGuardada);
        when(transaccionRepository.findById(120L)).thenReturn(Optional.of(txGuardada));
        when(gestoPagoTxClient.enviarTransaccion(any(), any(), any(), any(), any()))
                .thenThrow(new ExternalServiceException("Respuesta ambigua HTTP 502 de Gestopago", true));

        ExternalServiceException ex = assertThrows(ExternalServiceException.class,
                () -> transaccionService.procesarTransaccion(request));

        assertEquals(EstadoTransaccion.EN_CONCILIACION, txGuardada.getEstatus());
        assertEquals(new BigDecimal("400.00"), cuentaMock.getSaldo(), "El saldo debe permanecer retenido en conciliación");
        assertNotNull(ex.getData());
        assertInstanceOf(TransaccionResponse.class, ex.getData());
        assertEquals("TX-AMBIGUO-502", ((TransaccionResponse) ex.getData()).getFolio());
    }

    @Test
    @DisplayName("18. Falla pre-envío (sin contactar a Gestopago) reembolsa automáticamente el saldo")
    void testErrorPreEnvioReembolsaAutomaticamente() {
        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-PRESEND")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-PRESEND")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));

        Transaccion txGuardada = Transaccion.builder()
                .id(121L)
                .folio("TX-PRESEND-01")
                .claveIdempotencia("IDEMP-PRESEND")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.PROCESANDO)
                .build();

        when(transaccionRepository.save(any(Transaccion.class))).thenReturn(txGuardada);
        when(transaccionRepository.findById(121L)).thenReturn(Optional.of(txGuardada));
        when(gestoPagoTxClient.enviarTransaccion(any(), any(), any(), any(), any()))
                .thenThrow(new ExternalServiceException("No se encontró token activo de Gestopago antes de enviar.", false));

        assertThrows(ExternalServiceException.class, () -> transaccionService.procesarTransaccion(request));

        assertEquals(EstadoTransaccion.FALLIDA, txGuardada.getEstatus());
        assertEquals(new BigDecimal("500.00"), cuentaMock.getSaldo(), "El saldo debe haberse reembolsado íntegramente");
    }

    @Test
    @DisplayName("19. Guardia anti-doble reembolso: revertir una transacción ya FALLIDA no vuelve a sumar saldo")
    void testGuardiaAntiDobleReembolso() {
        Transaccion txYaFallida = Transaccion.builder()
                .id(130L)
                .folio("TX-YA-FALLIDA")
                .numeroCuenta("1234567890")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.FALLIDA)
                .build();

        when(transaccionRepository.findById(130L)).thenReturn(Optional.of(txYaFallida));

        transaccionHelper.revertirPorRechazoProveedor(130L, "03", "Carrier down");

        assertEquals(new BigDecimal("500.00"), cuentaMock.getSaldo(), "No debe reembolsar una segunda vez");
        verify(cuentaRepository, never()).findByNumeroCuentaWithLock(any());
    }

    @Test
    @DisplayName("20. Recargas telefónicas rechazan referencias inválidas o LADA no mexicana antes de cobrar")
    void testRecargaExigeTelefonoMexicano10DigitosConLadaValida() {
        TransaccionRequest reqLadaMala = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-BAD-LADA")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("1991234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-BAD-LADA")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));

        assertThrows(ValidationException.class, () -> transaccionService.procesarTransaccion(reqLadaMala));
        verify(gestoPagoTxClient, never()).enviarTransaccion(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("21. Pago de servicios (CFE) acepta referencia de recibo y rechaza espacios")
    void testServicioAceptaReferenciaReciboYRechazaEspacios() {
        CatProductXmlDto.ProductXmlItem cfe = new CatProductXmlDto.ProductXmlItem();
        cfe.setIdServicio("100");
        cfe.setServicio("CFE");
        cfe.setIdProducto("1001");
        cfe.setNombreProducto("CFE Pago de Luz");
        cfe.setPrecio("0.0");
        cfe.setTipoFront("2");

        TransaccionRequest reqEspacios = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-CFE-BAD")
                .numeroCuenta("1234567890")
                .idServicio("100")
                .idProducto("1001")
                .monto(new BigDecimal("250.00"))
                .referencia("1234 5678")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-CFE-BAD")).thenReturn(Optional.empty());
        when(productService.buscarProducto("100", "1001")).thenReturn(Optional.of(cfe));

        assertThrows(ValidationException.class, () -> transaccionService.procesarTransaccion(reqEspacios));
        verify(gestoPagoTxClient, never()).enviarTransaccion(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("22. Transacción exitosa persiste la leyenda del producto y envía ticket automático al correo")
    void testTransaccionExitosaEnviaTicketConLeyenda() {
        productoMock.setLegend("Soporte 24h al *787. Conserva tu comprobante ABIB.");
        TicketEmailService ticketEmailServiceMock = mock(TicketEmailService.class);
        transaccionService.setTicketEmailService(ticketEmailServiceMock);

        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-TICKET-1")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-TICKET-1")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));

        Transaccion txGuardada = Transaccion.builder()
                .id(210L)
                .folio("TX-TICKET-210")
                .claveIdempotencia("IDEMP-TICKET-1")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .nombreServicio("ABIB")
                .idProducto("14302")
                .nombreProducto("ABIB 100")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.PROCESANDO)
                .leyendaProducto("Soporte 24h al *787. Conserva tu comprobante ABIB.")
                .correoTicket("carlos@empresa.com")
                .ticketEnviadoCorreo(Boolean.FALSE)
                .build();

        when(transaccionRepository.save(any(Transaccion.class))).thenReturn(txGuardada);
        when(transaccionRepository.findById(210L)).thenReturn(Optional.of(txGuardada));
        when(gestoPagoTxClient.enviarTransaccion("2284", "14302", new BigDecimal("100.00"), "4181234567", "TX-TICKET-210"))
                .thenReturn(GestoPagoTxResult.exitoso("AUT-TK-99", "00", "Recarga exitosa"));
        when(ticketEmailServiceMock.enviarTicketTransaccion(any(Transaccion.class), eq("carlos@empresa.com")))
                .thenReturn(true);

        TransaccionResponse response = transaccionService.procesarTransaccion(request);

        assertEquals("Soporte 24h al *787. Conserva tu comprobante ABIB.", response.getLeyendaProducto());
        assertTrue(Boolean.TRUE.equals(response.getTicketEnviadoCorreo()));
        verify(ticketEmailServiceMock, times(1)).enviarTicketTransaccion(any(Transaccion.class), eq("carlos@empresa.com"));
    }

    @Test
    @DisplayName("23. reenviarTicket permite operaciones exitosas y rechazadas, y rechaza pendientes en conciliación")
    void testReenviarTicket() {
        TicketEmailService ticketEmailServiceMock = mock(TicketEmailService.class);
        transaccionService.setTicketEmailService(ticketEmailServiceMock);

        Transaccion txExitosa = Transaccion.builder()
                .id(300L)
                .folio("TX-REENVIO-1")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .nombreServicio("ABIB")
                .idProducto("14302")
                .nombreProducto("ABIB 100")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.EXITOSA)
                .leyendaProducto("Leyenda oficial ABIB")
                .correoTicket("carlos@empresa.com")
                .build();

        when(transaccionRepository.findByFolio("TX-REENVIO-1")).thenReturn(Optional.of(txExitosa));
        when(transaccionRepository.findById(300L)).thenReturn(Optional.of(txExitosa));
        when(transaccionRepository.save(any(Transaccion.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ticketEmailServiceMock.enviarTicketTransaccion(any(Transaccion.class), eq("carlos@empresa.com")))
                .thenReturn(true);

        var req = new com.proyecto.servicios.model.sf.TransaccionConsultaRequest();
        req.setFolio("TX-REENVIO-1");
        TransaccionResponse res = transaccionService.reenviarTicket(req);

        assertTrue(Boolean.TRUE.equals(res.getTicketEnviadoCorreo()));
        assertEquals("Leyenda oficial ABIB", res.getLeyendaProducto());

        Transaccion txFallida = Transaccion.builder()
                .id(301L)
                .folio("TX-FALLIDA-1")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .nombreServicio("ABIB")
                .nombreProducto("ABIB 100")
                .estatus(EstadoTransaccion.FALLIDA)
                .leyendaProducto("Leyenda oficial ABIB rechazo")
                .correoTicket("carlos@empresa.com")
                .build();
        when(transaccionRepository.findByFolio("TX-FALLIDA-1")).thenReturn(Optional.of(txFallida));
        when(transaccionRepository.findById(301L)).thenReturn(Optional.of(txFallida));
        var reqFallida = new com.proyecto.servicios.model.sf.TransaccionConsultaRequest();
        reqFallida.setFolio("TX-FALLIDA-1");
        TransaccionResponse resFallida = transaccionService.reenviarTicket(reqFallida);
        assertEquals(EstadoTransaccion.FALLIDA, resFallida.getEstatus());

        Transaccion txPendiente = Transaccion.builder()
                .id(302L)
                .folio("TX-PEND-1")
                .cuenta(cuentaMock)
                .estatus(EstadoTransaccion.EN_CONCILIACION)
                .build();
        when(transaccionRepository.findByFolio("TX-PEND-1")).thenReturn(Optional.of(txPendiente));
        var reqPendiente = new com.proyecto.servicios.model.sf.TransaccionConsultaRequest();
        reqPendiente.setFolio("TX-PEND-1");
        assertThrows(BusinessException.class, () -> transaccionService.reenviarTicket(reqPendiente));
    }

    @Test
    @DisplayName("24. Cuando una compra es rechazada por el proveedor, se reembolsa el saldo y se envía ticket con leyenda")
    void testTransaccionRechazadaEnviaTicketConLeyenda() {
        productoMock.setLegend("Soporte 24h al *787. Conserva tu ticket.");
        TicketEmailService ticketEmailServiceMock = mock(TicketEmailService.class);
        transaccionService.setTicketEmailService(ticketEmailServiceMock);

        TransaccionRequest request = TransaccionRequest.builder()
                .claveIdempotencia("IDEMP-REJ-TK")
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .idProducto("14302")
                .monto(new BigDecimal("100.00"))
                .referencia("4181234567")
                .build();

        when(transaccionRepository.findByClaveIdempotencia("IDEMP-REJ-TK")).thenReturn(Optional.empty());
        when(productService.buscarProducto("2284", "14302")).thenReturn(Optional.of(productoMock));
        when(cuentaRepository.findByNumeroCuentaWithLock("1234567890")).thenReturn(Optional.of(cuentaMock));

        Transaccion txGuardada = Transaccion.builder()
                .id(410L)
                .folio("TX-REJ-410")
                .claveIdempotencia("IDEMP-REJ-TK")
                .cuenta(cuentaMock)
                .numeroCuenta("1234567890")
                .idServicio("2284")
                .nombreServicio("ABIB")
                .idProducto("14302")
                .nombreProducto("ABIB 100")
                .referencia("4181234567")
                .monto(new BigDecimal("100.00"))
                .estatus(EstadoTransaccion.PROCESANDO)
                .leyendaProducto("Soporte 24h al *787. Conserva tu ticket.")
                .correoTicket("carlos@empresa.com")
                .ticketEnviadoCorreo(Boolean.FALSE)
                .build();

        when(transaccionRepository.save(any(Transaccion.class))).thenReturn(txGuardada);
        when(transaccionRepository.findById(410L)).thenReturn(Optional.of(txGuardada));
        when(gestoPagoTxClient.enviarTransaccion("2284", "14302", new BigDecimal("100.00"), "4181234567", "TX-REJ-410"))
                .thenReturn(GestoPagoTxResult.fallido("05", "IP no autorizada en proveedor"));
        when(ticketEmailServiceMock.enviarTicketTransaccion(any(Transaccion.class), eq("carlos@empresa.com")))
                .thenReturn(true);

        assertThrows(BusinessException.class, () -> transaccionService.procesarTransaccion(request));
        assertEquals(EstadoTransaccion.FALLIDA, txGuardada.getEstatus());
        assertEquals(new BigDecimal("500.00"), cuentaMock.getSaldo());
        verify(ticketEmailServiceMock, times(1)).enviarTicketTransaccion(any(Transaccion.class), eq("carlos@empresa.com"));
    }
}
