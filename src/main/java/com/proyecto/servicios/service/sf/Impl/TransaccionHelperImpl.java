package com.proyecto.servicios.service.sf.Impl;

import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.exceptions.BusinessException;
import com.proyecto.servicios.exceptions.DuplicateResourceException;
import com.proyecto.servicios.exceptions.ResourceNotFoundException;
import com.proyecto.servicios.exceptions.UnauthorizedAccessException;
import com.proyecto.servicios.exceptions.ValidationException;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.gestopago.GestoPagoTxResult;
import com.proyecto.servicios.model.sf.ResultadoConciliacion;
import com.proyecto.servicios.model.sf.TransaccionRequest;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.repositorys.sf.TransaccionRepository;
import com.proyecto.servicios.service.sf.TransaccionHelper;
import com.proyecto.servicios.util.DataMaskingUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class TransaccionHelperImpl implements TransaccionHelper {

    private final CuentaRepository cuentaRepository;
    private final TransaccionRepository transaccionRepository;

    public TransaccionHelperImpl(CuentaRepository cuentaRepository, TransaccionRepository transaccionRepository) {
        this.cuentaRepository = cuentaRepository;
        this.transaccionRepository = transaccionRepository;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Transaccion debitarYCrearTransaccion(TransaccionRequest request, CatProductXmlDto.ProductXmlItem producto,
                                               String correoAutenticado, boolean esAdmin) {
        // 1. Bloqueo pesimista sobre la cuenta para evitar condiciones de carrera (Race Conditions)
        Cuenta cuenta = cuentaRepository.findByNumeroCuentaWithLock(request.getNumeroCuenta().trim())
                .orElseThrow(() -> new ResourceNotFoundException("Cuenta no encontrada con número: " + request.getNumeroCuenta()));

        // 2. Validación de estatus de la cuenta
        if (!"ACTIVA".equalsIgnoreCase(cuenta.getEstatus())) {
            throw new BusinessException("La cuenta " + DataMaskingUtils.maskNumeroCuenta(cuenta.getNumeroCuenta()) +
                    " se encuentra en estatus '" + cuenta.getEstatus() + "'. No es posible realizar cargos.");
        }

        // 3. Validación de que el cliente titular se encuentre activo
        if (cuenta.getCliente() != null && Boolean.FALSE.equals(cuenta.getCliente().getActivo())) {
            throw new BusinessException("El cliente titular de la cuenta se encuentra inactivo y no está autorizado para operar.");
        }

        // 4. Validación fail-closed de identidad y autorización del cliente sobre la cuenta
        if (!esAdmin) {
            if (correoAutenticado == null || correoAutenticado.isBlank()) {
                throw new UnauthorizedAccessException("Se requiere autenticación válida para realizar cargos sobre una cuenta.");
            }
            if (cuenta.getCliente() != null) {
                String correoCliente = cuenta.getCliente().getCorreoElectronico();
                if (correoCliente == null || !correoCliente.trim().equalsIgnoreCase(correoAutenticado.trim())) {
                    log.warn("Intento de débito no autorizado: usuario={} sobre cuenta={}",
                            DataMaskingUtils.maskCorreo(correoAutenticado),
                            DataMaskingUtils.maskNumeroCuenta(cuenta.getNumeroCuenta()));
                    throw new UnauthorizedAccessException("No tiene autorización para realizar cargos sobre esta cuenta.");
                }
            }
        }

        // 5. Doble verificación de clave de idempotencia bajo bloqueo pesimista (evita race condition concurrente)
        Optional<Transaccion> duplicadaPorClave = transaccionRepository.findByClaveIdempotencia(request.getClaveIdempotencia().trim());
        if (duplicadaPorClave.isPresent()) {
            Transaccion previa = duplicadaPorClave.get();
            throw new DuplicateResourceException(
                    "La clave de idempotencia '" + request.getClaveIdempotencia()
                    + "' ya está registrada con estatus " + previa.getEstatus() + " (Folio: " + previa.getFolio() + ")."
            );
        }

        // 5b. Prevención de reintentos ciegos o cargos duplicados bajo el bloqueo pesimista:
        // Si existe una operación idéntica en PROCESANDO o EN_CONCILIACION, no se permite reintentar sin conciliar primero
        Optional<Transaccion> pendienteOpt = transaccionRepository
                .findFirstByNumeroCuentaAndIdServicioAndIdProductoAndReferenciaAndMontoAndEstatusIn(
                        cuenta.getNumeroCuenta(),
                        request.getIdServicio().trim(),
                        request.getIdProducto().trim(),
                        request.getReferencia().trim(),
                        request.getMonto(),
                        List.of(EstadoTransaccion.PROCESANDO, EstadoTransaccion.EN_CONCILIACION)
                );
        if (pendienteOpt.isPresent()) {
            Transaccion pendiente = pendienteOpt.get();
            throw new DuplicateResourceException(
                    "Existe una operación idéntica en estado " + pendiente.getEstatus() +
                    " (Folio: " + pendiente.getFolio() + "). Antes de reintentar una operación financiera, " +
                    "debe consultar o conciliar el estado de la transacción previa para evitar cargos duplicados.");
        }

        // 6. Verificación de saldo disponible suficiente
        if (cuenta.getSaldo().compareTo(request.getMonto()) < 0) {
            log.warn("Saldo insuficiente en cuenta={}: disponible={}, requerido={}",
                    DataMaskingUtils.maskNumeroCuenta(cuenta.getNumeroCuenta()), cuenta.getSaldo(), request.getMonto());
            throw new BusinessException("Saldo insuficiente en la cuenta. Saldo disponible: $" +
                    cuenta.getSaldo() + ", Monto requerido: $" + request.getMonto());
        }

        // 7. Aplicar débito preventivo / reserva de fondos
        cuenta.setSaldo(cuenta.getSaldo().subtract(request.getMonto()));
        cuentaRepository.save(cuenta);
        log.info("Débito preventivo aplicado exitosamente a cuenta {}. Nuevo saldo: ${}",
                DataMaskingUtils.maskNumeroCuenta(cuenta.getNumeroCuenta()), cuenta.getSaldo());

        // 8. Generación de folio único y persistencia de la transacción en estado PROCESANDO
        String folio = generarFolio();
        String nombreServicio = producto != null && producto.getServicio() != null && !producto.getServicio().isBlank()
                ? producto.getServicio().trim()
                : "SERVICIO";
        String leyenda = (producto != null && producto.getLegend() != null && !producto.getLegend().isBlank())
                ? producto.getLegend().trim()
                : "Conserva tu comprobante de pago para cualquier aclaración con " + nombreServicio + ".";
        String correoCliente = (cuenta.getCliente() != null && cuenta.getCliente().getCorreoElectronico() != null
                && !cuenta.getCliente().getCorreoElectronico().isBlank())
                ? cuenta.getCliente().getCorreoElectronico().trim()
                : correoAutenticado;

        Transaccion transaccion = Transaccion.builder()
                .folio(folio)
                .claveIdempotencia(request.getClaveIdempotencia().trim())
                .cuenta(cuenta)
                .numeroCuenta(cuenta.getNumeroCuenta())
                .idServicio(request.getIdServicio().trim())
                .nombreServicio(nombreServicio)
                .idProducto(request.getIdProducto().trim())
                .nombreProducto(producto != null ? producto.getNombreProducto() : "PRODUCTO")
                .referencia(request.getReferencia().trim())
                .monto(request.getMonto())
                .estatus(EstadoTransaccion.PROCESANDO)
                .leyendaProducto(leyenda)
                .correoTicket(correoCliente)
                .ticketEnviadoCorreo(Boolean.FALSE)
                .motivoFallo(null)
                .build();

        Transaccion guardada = transaccionRepository.save(transaccion);
        log.info("Transacción creada y registrada con folio={}, estatus={}", guardada.getFolio(), guardada.getEstatus());
        return guardada;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Transaccion confirmarTransaccionExitosa(Long transaccionId, GestoPagoTxResult resultado) {
        Transaccion tx = transaccionRepository.findById(transaccionId)
                .orElseThrow(() -> new ResourceNotFoundException("Transacción no encontrada con ID: " + transaccionId));

        if (tx.getEstatus() == EstadoTransaccion.EXITOSA || tx.getEstatus() == EstadoTransaccion.CONCILIADA_EXITOSA) {
            return tx;
        }
        if (tx.getEstatus() != EstadoTransaccion.PROCESANDO) {
            throw new BusinessException("No se puede confirmar como EXITOSA una transacción en estatus " + tx.getEstatus());
        }

        tx.setEstatus(EstadoTransaccion.EXITOSA);
        tx.setCodigoRespuestaProveedor(resultado.getCodigoMensaje());
        tx.setMensajeProveedor(resultado.getMensaje());
        tx.setNumAutorizacionProveedor(resultado.getNumAutorizacion());
        tx.setMotivoFallo(null);

        Transaccion actualizada = transaccionRepository.save(tx);
        log.info("Transacción folio={} confirmada como EXITOSA. Autorización proveedor: {}",
                actualizada.getFolio(), actualizada.getNumAutorizacionProveedor());
        return actualizada;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Transaccion revertirPorRechazoProveedor(Long transaccionId, String codigoError, String mensajeError) {
        Transaccion tx = transaccionRepository.findById(transaccionId)
                .orElseThrow(() -> new ResourceNotFoundException("Transacción no encontrada con ID: " + transaccionId));

        // Guardia anti doble reembolso: solo una transacción en PROCESANDO puede revertirse automáticamente.
        if (tx.getEstatus() != EstadoTransaccion.PROCESANDO) {
            log.warn("Intento de reversión omitido para folio={} porque su estatus actual es {}", tx.getFolio(), tx.getEstatus());
            return tx;
        }

        // Compensación atómica: Se re-bloquea la cuenta y se reembolsa el saldo debitado
        Cuenta cuenta = cuentaRepository.findByNumeroCuentaWithLock(tx.getNumeroCuenta())
                .orElseThrow(() -> new ResourceNotFoundException("Cuenta no encontrada para reembolso: " + tx.getNumeroCuenta()));

        cuenta.setSaldo(cuenta.getSaldo().add(tx.getMonto()));
        cuentaRepository.save(cuenta);

        tx.setEstatus(EstadoTransaccion.FALLIDA);
        tx.setCodigoRespuestaProveedor(codigoError);
        tx.setMensajeProveedor(mensajeError);
        tx.setMotivoFallo("Rechazo confirmado por Gestopago: " + mensajeError + ". Saldo reembolsado.");

        Transaccion actualizada = transaccionRepository.save(tx);
        log.info("Transacción folio={} marcada como FALLIDA. Saldo ${} reembolsado a cuenta {}. Nuevo saldo: ${}",
                actualizada.getFolio(), tx.getMonto(),
                DataMaskingUtils.maskNumeroCuenta(cuenta.getNumeroCuenta()), cuenta.getSaldo());
        return actualizada;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Transaccion marcarEnConciliacion(Long transaccionId, String motivoTimeout) {
        Transaccion tx = transaccionRepository.findById(transaccionId)
                .orElseThrow(() -> new ResourceNotFoundException("Transacción no encontrada con ID: " + transaccionId));

        if (tx.getEstatus() != EstadoTransaccion.PROCESANDO) {
            log.warn("Transacción folio={} ya se encuentra en estatus {}, omitiendo transición a EN_CONCILIACION.", tx.getFolio(), tx.getEstatus());
            return tx;
        }

        // REGLA FINANCIERA: NO SE REEMBOLSA EN TIMEOUT NI RESPUESTA AMBIGUA
        tx.setEstatus(EstadoTransaccion.EN_CONCILIACION);
        tx.setMotivoFallo(motivoTimeout);

        Transaccion actualizada = transaccionRepository.save(tx);
        log.warn("Transacción folio={} retenida en estado EN_CONCILIACION por timeout o falla ambigua externa. Saldo retenido.",
                actualizada.getFolio());
        return actualizada;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Transaccion conciliar(String folio, ResultadoConciliacion resultado, String numAutorizacion, String motivo) {
        // Bloqueo pesimista sobre la transacción para impedir doble conciliación/doble reembolso concurrente
        Transaccion tx = transaccionRepository.findByFolioWithLock(folio.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Transacción no encontrada con folio: " + folio));

        if (tx.getEstatus() != EstadoTransaccion.EN_CONCILIACION && tx.getEstatus() != EstadoTransaccion.PROCESANDO) {
            throw new ValidationException("Solo se pueden conciliar transacciones en estado EN_CONCILIACION o PROCESANDO. Estatus actual: " + tx.getEstatus());
        }

        if (resultado == ResultadoConciliacion.APROBADA) {
            tx.setEstatus(EstadoTransaccion.CONCILIADA_EXITOSA);
            tx.setNumAutorizacionProveedor(numAutorizacion != null ? numAutorizacion.trim() : "CONCILIACION_MANUAL");
            tx.setMensajeProveedor("Conciliación exitosa confirmada con proveedor: " + motivo);
            tx.setMotivoFallo(null);
            log.info("Transacción folio={} conciliada como EXITOSA. Débito confirmado permanentemente.", tx.getFolio());
        } else {
            // Reembolso del saldo retenido
            Cuenta cuenta = cuentaRepository.findByNumeroCuentaWithLock(tx.getNumeroCuenta())
                    .orElseThrow(() -> new ResourceNotFoundException("Cuenta no encontrada para reembolso: " + tx.getNumeroCuenta()));

            cuenta.setSaldo(cuenta.getSaldo().add(tx.getMonto()));
            cuentaRepository.save(cuenta);

            tx.setEstatus(EstadoTransaccion.CONCILIADA_REEMBOLSADA);
            tx.setMensajeProveedor("Conciliación con rechazo de proveedor: " + motivo);
            tx.setMotivoFallo("Rechazo verificado en conciliación: " + motivo + ". Saldo reembolsado al cliente.");
            log.info("Transacción folio={} conciliada con RECHAZO. Saldo ${} reembolsado a cuenta {}.",
                    tx.getFolio(), tx.getMonto(), DataMaskingUtils.maskNumeroCuenta(cuenta.getNumeroCuenta()));
        }

        return transaccionRepository.save(tx);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Transaccion registrarEnvioTicket(Long transaccionId, String leyendaFallback, String correoDestino, boolean enviado) {
        if (transaccionId == null) {
            return null;
        }
        Optional<Transaccion> opt = transaccionRepository.findById(transaccionId);
        if (opt.isEmpty()) {
            return null;
        }
        Transaccion tx = opt.get();
        if ((tx.getLeyendaProducto() == null || tx.getLeyendaProducto().isBlank())
                && leyendaFallback != null && !leyendaFallback.isBlank()) {
            tx.setLeyendaProducto(leyendaFallback.trim());
        }
        if ((tx.getCorreoTicket() == null || tx.getCorreoTicket().isBlank())
                && correoDestino != null && !correoDestino.isBlank()) {
            tx.setCorreoTicket(correoDestino.trim());
        }
        if (enviado) {
            tx.setTicketEnviadoCorreo(Boolean.TRUE);
            tx.setFechaEnvioTicket(LocalDateTime.now());
        }
        return transaccionRepository.save(tx);
    }

    private String generarFolio() {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String sufijo = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        return "TX-" + timestamp + "-" + sufijo;
    }
}
