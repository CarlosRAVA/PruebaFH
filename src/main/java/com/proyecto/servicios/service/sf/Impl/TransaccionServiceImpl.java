package com.proyecto.servicios.service.sf.Impl;

import com.proyecto.servicios.client.GestoPagoTxClient;
import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import com.proyecto.servicios.exceptions.BusinessException;
import com.proyecto.servicios.exceptions.DuplicateResourceException;
import com.proyecto.servicios.exceptions.ExternalServiceException;
import com.proyecto.servicios.exceptions.ExternalServiceTimeoutException;
import com.proyecto.servicios.exceptions.ResourceNotFoundException;
import com.proyecto.servicios.exceptions.UnauthorizedAccessException;
import com.proyecto.servicios.exceptions.ValidationException;
import com.proyecto.servicios.model.gestopago.CatProductXmlDto;
import com.proyecto.servicios.model.gestopago.GestoPagoTxResult;
import com.proyecto.servicios.model.sf.HistorialComprasRequest;
import com.proyecto.servicios.model.sf.HistorialPaginadoResponse;
import com.proyecto.servicios.model.sf.TransaccionConciliarRequest;
import com.proyecto.servicios.model.sf.TransaccionConsultaRequest;
import com.proyecto.servicios.model.sf.TransaccionRequest;
import com.proyecto.servicios.model.sf.TransaccionResponse;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.repositorys.sf.TransaccionRepository;
import com.proyecto.servicios.service.ProductService;
import com.proyecto.servicios.service.sf.TicketEmailService;
import com.proyecto.servicios.service.sf.TransaccionHelper;
import com.proyecto.servicios.service.sf.TransaccionService;
import com.proyecto.servicios.util.MexicanPhoneValidator;
import jakarta.persistence.criteria.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@Slf4j
public class TransaccionServiceImpl implements TransaccionService {

    private static final List<EstadoTransaccion> ESTATUS_HISTORIAL = List.of(
            EstadoTransaccion.EXITOSA,
            EstadoTransaccion.CONCILIADA_EXITOSA,
            EstadoTransaccion.FALLIDA,
            EstadoTransaccion.CONCILIADA_REEMBOLSADA,
            EstadoTransaccion.EN_CONCILIACION
    );

    private final TransaccionRepository transaccionRepository;
    private final ProductService productService;
    private final GestoPagoTxClient gestoPagoTxClient;
    private final TransaccionHelper transaccionHelper;

    @Autowired(required = false)
    private CuentaRepository cuentaRepository;

    @Autowired(required = false)
    private TicketEmailService ticketEmailService;

    @Autowired
    public TransaccionServiceImpl(TransaccionRepository transaccionRepository,
                                  ProductService productService,
                                  GestoPagoTxClient gestoPagoTxClient,
                                  TransaccionHelper transaccionHelper) {
        this.transaccionRepository = transaccionRepository;
        this.productService = productService;
        this.gestoPagoTxClient = gestoPagoTxClient;
        this.transaccionHelper = transaccionHelper;
    }

    public void setTicketEmailService(TicketEmailService ticketEmailService) {
        this.ticketEmailService = ticketEmailService;
    }

    @Override
    public TransaccionResponse procesarTransaccion(TransaccionRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String correoAutenticado = (auth != null && auth.isAuthenticated()) ? auth.getName() : null;
        boolean esAdmin = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));

        if (!esAdmin && (correoAutenticado == null || correoAutenticado.isBlank())) {
            throw new UnauthorizedAccessException("Debe iniciar sesión para procesar operaciones de pago.");
        }

        var existenteOpt = transaccionRepository.findByClaveIdempotencia(request.getClaveIdempotencia().trim());
        if (existenteOpt.isPresent()) {
            Transaccion existente = existenteOpt.get();
            validarPropiedadTransaccion(existente, correoAutenticado, esAdmin);

            if (existente.getEstatus() == EstadoTransaccion.EXITOSA
                    || existente.getEstatus() == EstadoTransaccion.CONCILIADA_EXITOSA) {
                boolean mismoPayload = existente.getNumeroCuenta() != null
                        && existente.getNumeroCuenta().equals(request.getNumeroCuenta().trim())
                        && existente.getIdServicio() != null
                        && existente.getIdServicio().equals(request.getIdServicio().trim())
                        && existente.getIdProducto() != null
                        && existente.getIdProducto().equals(request.getIdProducto().trim())
                        && existente.getMonto() != null
                        && existente.getMonto().compareTo(request.getMonto()) == 0;
                if (!mismoPayload) {
                    throw new DuplicateResourceException("La clave de idempotencia '" + request.getClaveIdempotencia()
                            + "' ya fue utilizada con parámetros financieros distintos.");
                }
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

        CatProductXmlDto.ProductXmlItem producto = productService.buscarProducto(request.getIdServicio().trim(), request.getIdProducto().trim())
                .orElseThrow(() -> new ResourceNotFoundException("El producto con ID " + request.getIdProducto() +
                        " y servicio " + request.getIdServicio() + " no existe en el catálogo oficial de Gestopago."));

        validarMontoContraCatalogo(producto, request.getMonto());
        validarReferenciaContraServicio(producto, request.getReferencia());

        Transaccion transaccion = transaccionHelper.debitarYCrearTransaccion(request, producto, correoAutenticado, esAdmin);

        try {
            GestoPagoTxResult resultadoProveedor = gestoPagoTxClient.enviarTransaccion(
                    transaccion.getIdServicio(),
                    transaccion.getIdProducto(),
                    transaccion.getMonto(),
                    transaccion.getReferencia(),
                    transaccion.getFolio()
            );

            if (resultadoProveedor.isExitoso()) {
                Transaccion confirmada = transaccionHelper.confirmarTransaccionExitosa(transaccion.getId(), resultadoProveedor);
                confirmada = despacharTicketCorreo(confirmada, producto, correoAutenticado);
                return new TransaccionResponse(confirmada);
            } else {
                Transaccion revertida = transaccionHelper.revertirPorRechazoProveedor(transaccion.getId(),
                        resultadoProveedor.getCodigoMensaje(), resultadoProveedor.getMensaje());
                despacharTicketCorreo(revertida, producto, correoAutenticado);
                throw new BusinessException("La transacción fue rechazada por el proveedor: " + resultadoProveedor.getMensaje() +
                        ". El saldo de $" + transaccion.getMonto() + " fue reembolsado a su cuenta.");
            }

        } catch (ExternalServiceTimeoutException timeoutEx) {
            transaccionHelper.marcarEnConciliacion(transaccion.getId(), timeoutEx.getMessage());

            TransaccionResponse datosConciliacion = construirRespuestaConciliacion(
                    transaccion,
                    "Operación en espera de conciliación por tiempo de espera agotado. El saldo permanece retenido de forma preventiva."
            );

            throw new ExternalServiceTimeoutException(
                    "Tiempo de espera agotado al comunicar con Gestopago. La operación no se asume fallida y ha pasado a estado EN_CONCILIACION (Folio: " +
                            transaccion.getFolio() + "). El saldo permanece en reserva preventiva hasta su verificación.",
                    datosConciliacion
            );
        } catch (ExternalServiceException extEx) {
            if (!extEx.isRequiereConciliacion()) {
                Transaccion revertida = transaccionHelper.revertirPorRechazoProveedor(
                        transaccion.getId(), "PRE_SEND_ERROR", extEx.getMessage());
                despacharTicketCorreo(revertida, producto, correoAutenticado);
                throw new ExternalServiceException(
                        extEx.getMessage() + " El saldo de $" + transaccion.getMonto() + " fue reembolsado automáticamente a su cuenta.",
                        false
                );
            }
            transaccionHelper.marcarEnConciliacion(transaccion.getId(), extEx.getMessage());
            TransaccionResponse datosConciliacion = construirRespuestaConciliacion(
                    transaccion,
                    "Error de comunicación o respuesta ambigua de Gestopago. La operación pasó a EN_CONCILIACION sin realizar cobros duplicados."
            );
            throw new ExternalServiceException(
                    "No se pudo confirmar la respuesta final de Gestopago. La operación ha pasado a estado EN_CONCILIACION (Folio: " +
                            transaccion.getFolio() + "). Verifique su estado antes de reintentar.",
                    datosConciliacion,
                    true
            );
        } catch (RuntimeException unexpectedEx) {
            if (unexpectedEx instanceof BusinessException) {
                throw unexpectedEx;
            }
            log.error("Excepción inesperada tras débito preventivo para folio={}. Pasando a EN_CONCILIACION.", transaccion.getFolio(), unexpectedEx);
            transaccionHelper.marcarEnConciliacion(transaccion.getId(), "Error inesperado en comunicación externa: " + unexpectedEx.getMessage());
            TransaccionResponse datosConciliacion = construirRespuestaConciliacion(
                    transaccion,
                    "Ocurrió una interrupción inesperada tras enviar la operación. Queda en estado EN_CONCILIACION para proteger su saldo."
            );
            throw new ExternalServiceException(
                    "Ocurrió una interrupción inesperada al procesar el pago. La operación quedó en estado EN_CONCILIACION (Folio: " +
                            transaccion.getFolio() + "). Consulte su estatus antes de reintentar.",
                    datosConciliacion,
                    true
            );
        }
    }

    private TransaccionResponse construirRespuestaConciliacion(Transaccion transaccion, String mensaje) {
        return TransaccionResponse.builder()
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
                .mensaje(mensaje)
                .fechaTransaccion(LocalDateTime.now())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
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

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String correoAutenticado = (auth != null && auth.isAuthenticated()) ? auth.getName() : null;
        boolean esAdmin = auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));

        if (!esAdmin && (correoAutenticado == null || correoAutenticado.isBlank())) {
            throw new UnauthorizedAccessException("Debe iniciar sesión para consultar transacciones.");
        }

        validarPropiedadTransaccion(transaccion, correoAutenticado, esAdmin);

        TransaccionResponse response = new TransaccionResponse(transaccion);
        if (response.getLeyendaProducto() == null || response.getLeyendaProducto().isBlank()) {
            response.setLeyendaProducto(resolverLeyendaProducto(transaccion, null));
        }
        return response;
    }

    private void validarPropiedadTransaccion(Transaccion transaccion, String correoAutenticado, boolean esAdmin) {
        if (esAdmin) {
            return;
        }
        if (correoAutenticado == null || correoAutenticado.isBlank()) {
            throw new UnauthorizedAccessException("No tiene autorización para consultar esta transacción.");
        }
        if (transaccion.getCuenta() != null && transaccion.getCuenta().getCliente() != null) {
            String correoCliente = transaccion.getCuenta().getCliente().getCorreoElectronico();
            if (correoCliente == null || !correoCliente.trim().equalsIgnoreCase(correoAutenticado.trim())) {
                throw new UnauthorizedAccessException("No tiene autorización para consultar esta transacción.");
            }
        }
    }

    @Override
    public TransaccionResponse conciliarTransaccion(TransaccionConciliarRequest request) {
        Transaccion conciliada = transaccionHelper.conciliar(
                request.getFolio(),
                request.getResultadoConfirmado(),
                request.getNumAutorizacion(),
                request.getMotivo()
        );
        if (conciliada.getEstatus() == EstadoTransaccion.CONCILIADA_EXITOSA
                || conciliada.getEstatus() == EstadoTransaccion.CONCILIADA_REEMBOLSADA) {
            conciliada = despacharTicketCorreo(conciliada, null, conciliada.getCorreoTicket());
        }
        return new TransaccionResponse(conciliada);
    }

    @Override
    public TransaccionResponse reenviarTicket(TransaccionConsultaRequest request) {
        Transaccion transaccion = null;
        if (request.getFolio() != null && !request.getFolio().isBlank()) {
            transaccion = transaccionRepository.findByFolio(request.getFolio().trim()).orElse(null);
        }
        if (transaccion == null && request.getClaveIdempotencia() != null && !request.getClaveIdempotencia().isBlank()) {
            transaccion = transaccionRepository.findByClaveIdempotencia(request.getClaveIdempotencia().trim()).orElse(null);
        }
        if (transaccion == null) {
            throw new ResourceNotFoundException("No se encontró ninguna transacción con el folio o clave proporcionados.");
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String correoAutenticado = (auth != null && auth.isAuthenticated()) ? auth.getName() : null;
        boolean esAdmin = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));

        if (!esAdmin && (correoAutenticado == null || correoAutenticado.isBlank())) {
            throw new UnauthorizedAccessException("Debe iniciar sesión para reenviar tickets.");
        }
        validarPropiedadTransaccion(transaccion, correoAutenticado, esAdmin);

        if (transaccion.getEstatus() != EstadoTransaccion.EXITOSA
                && transaccion.getEstatus() != EstadoTransaccion.CONCILIADA_EXITOSA
                && transaccion.getEstatus() != EstadoTransaccion.FALLIDA
                && transaccion.getEstatus() != EstadoTransaccion.CONCILIADA_REEMBOLSADA) {
            throw new BusinessException("Solo se pueden enviar tickets de transacciones finalizadas (exitosas o rechazadas). Estatus actual: "
                    + transaccion.getEstatus());
        }

        Transaccion actualizada = despacharTicketCorreo(transaccion, null, correoAutenticado);
        return new TransaccionResponse(actualizada);
    }

    @Override
    @Transactional(readOnly = true)
    public HistorialPaginadoResponse consultarHistorial(HistorialComprasRequest request) {
        HistorialComprasRequest filtro = request != null ? request : new HistorialComprasRequest();
        int page = filtro.getPage() != null && filtro.getPage() >= 0 ? filtro.getPage() : 0;
        int size = filtro.getSize() != null && filtro.getSize() > 0 ? filtro.getSize() : 10;

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String correoAutenticado = (auth != null && auth.isAuthenticated()) ? auth.getName() : null;
        boolean esAdmin = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));

        if (!esAdmin && (correoAutenticado == null || correoAutenticado.isBlank())) {
            throw new UnauthorizedAccessException("Debe iniciar sesión para consultar su historial de compras.");
        }

        String numeroCuenta = (filtro.getNumeroCuenta() != null && !filtro.getNumeroCuenta().isBlank())
                ? filtro.getNumeroCuenta().trim()
                : null;
        String busqueda = (filtro.getBusqueda() != null && !filtro.getBusqueda().isBlank())
                ? filtro.getBusqueda().trim()
                : null;

        if (numeroCuenta != null && !esAdmin && cuentaRepository != null) {
            Cuenta cuenta = cuentaRepository.findByNumeroCuenta(numeroCuenta).orElse(null);
            if (cuenta != null && cuenta.getCliente() != null && cuenta.getCliente().getCorreoElectronico() != null
                    && !cuenta.getCliente().getCorreoElectronico().equalsIgnoreCase(correoAutenticado)) {
                throw new UnauthorizedAccessException("No tiene autorización para consultar el historial de otra cuenta.");
            }
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "fechaCreacion"));
        Page<Transaccion> pagina;

        if (busqueda != null) {
            Specification<Transaccion> spec = construirSpecHistorial(correoAutenticado, esAdmin, numeroCuenta, busqueda);
            pagina = transaccionRepository.findAll(spec, pageable);
        } else if (numeroCuenta != null) {
            pagina = transaccionRepository.findByNumeroCuentaAndEstatusInOrderByFechaCreacionDesc(
                    numeroCuenta, ESTATUS_HISTORIAL, pageable);
        } else if (esAdmin) {
            pagina = transaccionRepository.findByEstatusInOrderByFechaCreacionDesc(ESTATUS_HISTORIAL, pageable);
        } else {
            pagina = transaccionRepository.findByCuentaClienteCorreoElectronicoIgnoreCaseAndEstatusInOrderByFechaCreacionDesc(
                    correoAutenticado, ESTATUS_HISTORIAL, pageable);
        }

        if (numeroCuenta != null && !esAdmin && pagina != null) {
            for (Transaccion tx : pagina.getContent()) {
                if (tx.getCuenta() != null && tx.getCuenta().getCliente() != null
                        && tx.getCuenta().getCliente().getCorreoElectronico() != null
                        && !tx.getCuenta().getCliente().getCorreoElectronico().equalsIgnoreCase(correoAutenticado)) {
                    throw new UnauthorizedAccessException("No tiene autorización para consultar el historial de otra cuenta.");
                }
            }
        }

        List<TransaccionResponse> operaciones = pagina != null
                ? pagina.getContent().stream().map(TransaccionResponse::new).collect(Collectors.toList())
                : List.of();

        return HistorialPaginadoResponse.builder()
                .operaciones(operaciones)
                .paginaActual(pagina != null ? pagina.getNumber() : page)
                .tamanoPagina(pagina != null ? pagina.getSize() : size)
                .totalElementos(pagina != null ? pagina.getTotalElements() : 0L)
                .totalPaginas(pagina != null ? pagina.getTotalPages() : 0)
                .tieneSiguiente(pagina != null && pagina.hasNext())
                .tieneAnterior(pagina != null && pagina.hasPrevious())
                .build();
    }

    private Specification<Transaccion> construirSpecHistorial(String correoAutenticado, boolean esAdmin,
                                                            String numeroCuenta, String busqueda) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(root.get("estatus").in(ESTATUS_HISTORIAL));

            if (!esAdmin) {
                predicates.add(cb.equal(
                        cb.lower(root.get("cuenta").get("cliente").get("correoElectronico")),
                        correoAutenticado.toLowerCase(Locale.ROOT)
                ));
            }
            if (numeroCuenta != null) {
                predicates.add(cb.equal(root.get("numeroCuenta"), numeroCuenta));
            }

            String patron = "%" + busqueda.toLowerCase(Locale.ROOT) + "%";
            Predicate porFolio = cb.like(cb.lower(root.get("folio")), patron);
            Predicate porProducto = cb.like(cb.lower(root.get("nombreProducto")), patron);
            Predicate porServicio = cb.like(cb.lower(root.get("nombreServicio")), patron);
            Predicate porAutorizacion = cb.like(cb.lower(root.get("numAutorizacionProveedor")), patron);
            predicates.add(cb.or(porFolio, porProducto, porServicio, porAutorizacion));

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private void validarMontoContraCatalogo(CatProductXmlDto.ProductXmlItem producto, BigDecimal monto) {
        if (producto.getPrecio() == null || producto.getPrecio().isBlank()) {
            return;
        }

        try {
            BigDecimal precioCatalogo = new BigDecimal(producto.getPrecio().trim());
            boolean esMontoVariable = "2".equals(producto.getTipoFront()) || precioCatalogo.compareTo(BigDecimal.ZERO) == 0;

            if (!esMontoVariable && precioCatalogo.compareTo(BigDecimal.ZERO) > 0) {
                if (precioCatalogo.compareTo(monto) != 0) {
                    log.warn("Monto manipulado detectado: producto={}, precioCatalogo={}, montoEnviado={}",
                            producto.getNombreProducto(), precioCatalogo, monto);
                    throw new ValidationException("El monto solicitado ($" + monto +
                            ") no coincide con el precio oficial establecido en catálogo para este producto ($" + precioCatalogo + ").");
                }
            } else {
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

    private void validarReferenciaContraServicio(CatProductXmlDto.ProductXmlItem producto, String referencia) {
        String ref = referencia != null ? referencia.trim() : "";
        MexicanPhoneValidator.TipoCampoServicio tipo = MexicanPhoneValidator.resolverTipoCampo(producto);

        if (tipo == MexicanPhoneValidator.TipoCampoServicio.TELEFONO_RECARGA) {
            if (!MexicanPhoneValidator.esTelefonoMexicanoValido(ref)) {
                throw new ValidationException(
                        "Para recargas telefónicas ingrese estrictamente un número de 10 dígitos numéricos con clave LADA válida de México.");
            }
            return;
        }

        if (tipo == MexicanPhoneValidator.TipoCampoServicio.REFERENCIA_SERVICIO) {
            if (!ref.matches("^[A-Za-z0-9-]{6,30}$")) {
                throw new ValidationException(
                        "Para el pago de servicios ingrese únicamente un número de referencia válido (6 a 30 caracteres alfanuméricos, sin espacios).");
            }
            return;
        }

        if (ref.length() < 4 || ref.length() > 50 || ref.chars().anyMatch(Character::isISOControl)) {
            throw new ValidationException("El dato de destino/referencia debe tener entre 4 y 50 caracteres válidos.");
        }
    }

    private Transaccion despacharTicketCorreo(Transaccion tx,
                                              CatProductXmlDto.ProductXmlItem productoHint,
                                              String correoFallback) {
        if (tx == null) {
            return null;
        }
        String leyenda = resolverLeyendaProducto(tx, productoHint);
        if (tx.getLeyendaProducto() == null || tx.getLeyendaProducto().isBlank()) {
            tx.setLeyendaProducto(leyenda);
        }

        String correoDestino = resolverCorreoTicket(tx, correoFallback);
        if (tx.getCorreoTicket() == null || tx.getCorreoTicket().isBlank()) {
            tx.setCorreoTicket(correoDestino);
        }

        boolean enviado = false;
        if (ticketEmailService != null && correoDestino != null && !correoDestino.isBlank()) {
            try {
                enviado = ticketEmailService.enviarTicketTransaccion(tx, correoDestino);
            } catch (Exception e) {
                log.warn("No se pudo enviar ticket por correo para folio={}: {}", tx.getFolio(), e.getMessage());
            }
        }

        if (enviado) {
            tx.setTicketEnviadoCorreo(Boolean.TRUE);
            tx.setFechaEnvioTicket(LocalDateTime.now());
        }

        try {
            Transaccion persistida = transaccionHelper.registrarEnvioTicket(
                    tx.getId(),
                    leyenda,
                    correoDestino,
                    enviado
            );
            if (persistida != null) {
                return persistida;
            }
        } catch (Exception e) {
            log.warn("No se pudo actualizar estado de ticket para folio={}: {}", tx.getFolio(), e.getMessage());
        }
        return tx;
    }

    private String resolverLeyendaProducto(Transaccion tx, CatProductXmlDto.ProductXmlItem productoHint) {
        if (tx.getLeyendaProducto() != null && !tx.getLeyendaProducto().isBlank()) {
            return tx.getLeyendaProducto().trim();
        }
        if (productoHint != null && productoHint.getLegend() != null && !productoHint.getLegend().isBlank()) {
            return productoHint.getLegend().trim();
        }
        if (tx.getIdServicio() != null && tx.getIdProducto() != null) {
            try {
                var prodOpt = productService.buscarProducto(tx.getIdServicio(), tx.getIdProducto());
                if (prodOpt.isPresent() && prodOpt.get().getLegend() != null && !prodOpt.get().getLegend().isBlank()) {
                    return prodOpt.get().getLegend().trim();
                }
            } catch (Exception ignored) {
            }
        }
        String servicio = (tx.getNombreServicio() != null && !tx.getNombreServicio().isBlank())
                ? tx.getNombreServicio().trim()
                : "el proveedor";
        return "Conserva tu comprobante de pago para cualquier aclaración con " + servicio + ".";
    }

    private String resolverCorreoTicket(Transaccion tx, String correoFallback) {
        if (tx.getCorreoTicket() != null && !tx.getCorreoTicket().isBlank()) {
            return tx.getCorreoTicket().trim();
        }
        if (tx.getCuenta() != null && tx.getCuenta().getCliente() != null
                && tx.getCuenta().getCliente().getCorreoElectronico() != null
                && !tx.getCuenta().getCliente().getCorreoElectronico().isBlank()) {
            return tx.getCuenta().getCliente().getCorreoElectronico().trim();
        }
        return correoFallback != null ? correoFallback.trim() : null;
    }
}
