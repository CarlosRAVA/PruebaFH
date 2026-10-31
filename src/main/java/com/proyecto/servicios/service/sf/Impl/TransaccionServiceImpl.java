package com.proyecto.servicios.service.sf.Impl;

import com.proyecto.servicios.client.GestoPagoTxClient;
import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.exceptions.BusinessException;
import com.proyecto.servicios.exceptions.DuplicateResourceException;
import com.proyecto.servicios.exceptions.ExternalServiceTimeoutException;
import com.proyecto.servicios.exceptions.ResourceNotFoundException;
import com.proyecto.servicios.exceptions.UnauthorizedAccessException;
import com.proyecto.servicios.exceptions.ValidationException;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.gestopago.GestoPagoTxResult;
import com.proyecto.servicios.model.sf.TransaccionConciliarRequest;
import com.proyecto.servicios.model.sf.TransaccionConsultaRequest;
import com.proyecto.servicios.model.sf.TransaccionRequest;
import com.proyecto.servicios.model.sf.TransaccionResponse;
import com.proyecto.servicios.repositorys.sf.TransaccionRepository;
import com.proyecto.servicios.service.ProductService;
import com.proyecto.servicios.service.sf.TransaccionHelper;
import com.proyecto.servicios.service.sf.TransaccionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
@Slf4j
public class TransaccionServiceImpl implements TransaccionService {

    private final TransaccionRepository transaccionRepository;
    private final ProductService productService;
    private final GestoPagoTxClient gestoPagoTxClient;
    private final TransaccionHelper transaccionHelper;

    public TransaccionServiceImpl(TransaccionRepository transaccionRepository,
                                  ProductService productService,
                                  GestoPagoTxClient gestoPagoTxClient,
                                  TransaccionHelper transaccionHelper) {
        this.transaccionRepository = transaccionRepository;
        this.productService = productService;
        this.gestoPagoTxClient = gestoPagoTxClient;
        this.transaccionHelper = transaccionHelper;
    }

    @Override
    public TransaccionResponse procesarTransaccion(TransaccionRequest request) {
        // 1. Control de Idempotencia: Prevención de cargos duplicados
        var existenteOpt = transaccionRepository.findByClaveIdempotencia(request.getClaveIdempotencia().trim());
        if (existenteOpt.isPresent()) {
            Transaccion existente = existenteOpt.get();
            if (existente.getEstatus() == EstadoTransaccion.EXITOSA
                    || existente.getEstatus() == EstadoTransaccion.CONCILIADA_EXITOSA) {
                log.info("Solicitud duplicada idempotente detectada. Retornando resultado exitoso previo. Folio: {}", existente.getFolio());
                return new TransaccionResponse(existente);
            }
            if (existente.getEstatus() == EstadoTransaccion.PROCESANDO
                    || existente.getEstatus() == EstadoTransaccion.EN_CONCILIACION) {
                throw new DuplicateResourceException("Ya existe una transacción en proceso o pendiente de conciliación con la misma clave de idempotencia: " +
                        request.getClaveIdempotencia());
            }
            throw new DuplicateResourceException("La clave de idempotencia '" + request.getClaveIdempotencia() +
                    "' ya fue utilizada en una operación finalizada con estatus '" + existente.getEstatus() + "'. Genere una nueva clave para reintentar.");
        }

        // 2. Validación de Catálogo y Reglas de Negocio de Montos
        CatProductXmlDto.ProductXmlItem producto = productService.buscarProducto(request.getIdServicio().trim(), request.getIdProducto().trim())
                .orElseThrow(() -> new ResourceNotFoundException("El producto con ID " + request.getIdProducto() +
                        " y servicio " + request.getIdServicio() + " no existe en el catálogo oficial de Gestopago."));

        validarMontoContraCatalogo(producto, request.getMonto());

        // 3. Obtención del usuario autenticado
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String correoAutenticado = (auth != null && auth.isAuthenticated()) ? auth.getName() : null;
        boolean esAdmin = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        // 4. Bloqueo Pesimista, Débito Preventivo y Registro de Transacción (Atómico y Aislado)
        Transaccion transaccion = transaccionHelper.debitarYCrearTransaccion(request, producto, correoAutenticado, esAdmin);

        // 5. Integración Externa con Gestopago sendTx.do (FUERA del bloqueo de base de datos)
        try {
            GestoPagoTxResult resultadoProveedor = gestoPagoTxClient.enviarTransaccion(
                    transaccion.getIdServicio(),
                    transaccion.getIdProducto(),
                    transaccion.getMonto(),
                    transaccion.getReferencia(),
                    transaccion.getFolio()
            );

            if (resultadoProveedor.isExitoso()) {
                // Escenario A: Éxito confirmado por Gestopago
                Transaccion confirmada = transaccionHelper.confirmarTransaccionExitosa(transaccion.getId(), resultadoProveedor);
                return new TransaccionResponse(confirmada);
            } else {
                // Escenario B: Rechazo confirmado por Gestopago (carrier sin saldo, referencia inválida, carrier down)
                // Se compensa y reembolsa el saldo inmediatamente al cliente
                transaccionHelper.revertirPorRechazoProveedor(transaccion.getId(),
                        resultadoProveedor.getCodigoMensaje(), resultadoProveedor.getMensaje());
                throw new BusinessException("La transacción fue rechazada por el proveedor: " + resultadoProveedor.getMensaje() +
                        ". El saldo de $" + transaccion.getMonto() + " fue reembolsado a su cuenta.");
            }

        } catch (ExternalServiceTimeoutException timeoutEx) {
            // Escenario C: Timeout o interrupción de red
            // REGLA CRÍTICA: NO reembolsar apresuradamente, mantener saldo en reserva preventiva
            transaccionHelper.marcarEnConciliacion(transaccion.getId(), timeoutEx.getMessage());

            TransaccionResponse datosConciliacion = TransaccionResponse.builder()
                    .folio(transaccion.getFolio())
                    .claveIdempotencia(transaccion.getClaveIdempotencia())
                    .numeroCuenta(transaccion.getNumeroCuenta())
                    .idServicio(transaccion.getIdServicio())
                    .nombreServicio(transaccion.getNombreServicio())
                    .idProducto(transaccion.getIdProducto())
                    .nombreProducto(transaccion.getNombreProducto())
                    .referencia(transaccion.getReferencia())
                    .monto(transaccion.getMonto())
                    .estatus(EstadoTransaccion.EN_CONCILIACION)
                    .mensaje("Operación en espera de conciliación. El saldo ha quedado retenido de forma preventiva.")
                    .fechaTransaccion(LocalDateTime.now())
                    .build();

            throw new ExternalServiceTimeoutException(
                    "Tiempo de espera agotado al comunicar con Gestopago. La operación no se asume fallida y ha pasado a estado EN_CONCILIACION (Folio: " +
                            transaccion.getFolio() + "). El saldo permanece en reserva preventiva hasta su verificación.",
                    datosConciliacion
            );
        }
    }

    @Override
    public TransaccionResponse consultarTransaccion(TransaccionConsultaRequest request) {
        Transaccion transaccion = null;
        if (request.getFolio() != null && !request.getFolio().isBlank()) {
            transaccion = transaccionRepository.findByFolio(request.getFolio().trim()).orElse(null);
        }
        if (transaccion == null && request.getClaveIdempotencia() != null && !request.getClaveIdempotencia().isBlank()) {
            transaccion = transaccionRepository.findByClaveIdempotencia(request.getClaveIdempotencia().trim()).orElse(null);
        }

        if (transaccion == null) {
            throw new ResourceNotFoundException("No se encontró ninguna transacción con el folio o clave de idempotencia proporcionados.");
        }

        // Validación de autorización: un cliente solo puede consultar sus propias transacciones
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String correoAutenticado = (auth != null && auth.isAuthenticated()) ? auth.getName() : null;
        boolean esAdmin = auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        if (!esAdmin && correoAutenticado != null && transaccion.getCuenta() != null && transaccion.getCuenta().getCliente() != null) {
            String correoCliente = transaccion.getCuenta().getCliente().getCorreoElectronico();
            if (correoCliente != null && !correoCliente.equalsIgnoreCase(correoAutenticado)) {
                throw new UnauthorizedAccessException("No tiene autorización para consultar esta transacción.");
            }
        }

        return new TransaccionResponse(transaccion);
    }

    @Override
    public TransaccionResponse conciliarTransaccion(TransaccionConciliarRequest request) {
        Transaccion conciliada = transaccionHelper.conciliar(
                request.getFolio(),
                request.getResultadoConfirmado(),
                request.getNumAutorizacion(),
                request.getMotivo()
        );
        return new TransaccionResponse(conciliada);
    }

    private void validarMontoContraCatalogo(CatProductXmlDto.ProductXmlItem producto, BigDecimal monto) {
        if (producto.getPrecio() == null || producto.getPrecio().isBlank()) {
            return;
        }

        try {
            BigDecimal precioCatalogo = new BigDecimal(producto.getPrecio().trim());
            boolean esMontoVariable = "2".equals(producto.getTipoFront()) || precioCatalogo.compareTo(BigDecimal.ZERO) == 0;

            if (!esMontoVariable && precioCatalogo.compareTo(BigDecimal.ZERO) > 0) {
                // Producto con precio fijo obligatorio (tipoFront=1 o precio > 0 fijo: recargas, paquetes, boletos)
                if (precioCatalogo.compareTo(monto) != 0) {
                    log.warn("Monto manipulado detectado: producto={}, precioCatalogo={}, montoEnviado={}",
                            producto.getNombreProducto(), precioCatalogo, monto);
                    throw new ValidationException("El monto solicitado ($" + monto +
                            ") no coincide con el precio oficial establecido en catálogo para este producto ($" + precioCatalogo + ").");
                }
            } else {
                // Producto con monto abierto o variable (tipoFront=2 o precio=0.0: recibo de luz CFE, agua, teléfono)
                BigDecimal minimo = precioCatalogo.compareTo(BigDecimal.ONE) > 0 ? precioCatalogo : BigDecimal.ONE;
                BigDecimal maximo = new BigDecimal("50000.00");
                if (monto.compareTo(minimo) < 0 || monto.compareTo(maximo) > 0) {
                    throw new ValidationException("Para pagos de servicios con monto variable, el importe debe situarse entre $" +
                            minimo + " y $" + maximo + ".");
                }
            }
        } catch (NumberFormatException e) {
            log.warn("Precio de catálogo no numérico para producto={}: '{}'", producto.getNombreProducto(), producto.getPrecio());
        }
    }
}
