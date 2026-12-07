package com.proyecto.servicios.service.sf.Impl;

import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.exceptions.ResourceNotFoundException;
import com.proyecto.servicios.exceptions.UnauthorizedAccessException;
import com.proyecto.servicios.exceptions.ValidationException;
import com.proyecto.servicios.model.sf.CuentaEstatusUpdateRequest;
import com.proyecto.servicios.model.sf.CuentaNumeroRequest;
import com.proyecto.servicios.model.sf.CuentaRequest;
import com.proyecto.servicios.model.sf.CuentaResponse;
import com.proyecto.servicios.model.sf.CuentaSearchRequest;
import com.proyecto.servicios.repositorys.sf.ClienteRepository;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.repositorys.sf.CuentaSpecification;
import com.proyecto.servicios.service.sf.CuentaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class CuentaServiceImpl implements CuentaService {

    @Autowired
    private CuentaRepository cuentaRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Override
    @Transactional(readOnly = true)
    public List<CuentaResponse> buscarCuentas(CuentaSearchRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean esAdmin = esAdmin(auth);
        String correoAutenticado = obtenerCorreoAutenticado(auth);

        if (!esAdmin && correoAutenticado == null) {
            throw new UnauthorizedAccessException("Debe iniciar sesión para consultar cuentas.");
        }

        if (!esAdmin && request != null && request.getClienteId() != null) {
            Cliente clienteObjetivo = clienteRepository.findById(request.getClienteId()).orElse(null);
            if (clienteObjetivo != null && clienteObjetivo.getCorreoElectronico() != null
                    && !clienteObjetivo.getCorreoElectronico().trim().equalsIgnoreCase(correoAutenticado)) {
                throw new UnauthorizedAccessException("No tiene autorización para consultar cuentas de otro cliente.");
            }
        }

        Specification<Cuenta> spec = CuentaSpecification.conFiltros(request);
        if (!esAdmin) {
            String correoLower = correoAutenticado.toLowerCase(Locale.ROOT);
            Specification<Cuenta> soloPropias = (root, query, cb) ->
                    cb.equal(cb.lower(root.get("cliente").get("correoElectronico")), correoLower);
            spec = spec.and(soloPropias);
        }

        return cuentaRepository.findAll(spec)
                .stream().map(CuentaResponse::new).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public CuentaResponse consultarPorNumero(CuentaNumeroRequest request) {
        return consultarPorNumero(request.getNumeroCuenta());
    }

    @Override
    @Transactional(readOnly = true)
    public CuentaResponse consultarPorNumero(String numeroCuenta) {
        Cuenta cuenta = cuentaRepository.findByNumeroCuenta(numeroCuenta)
                .orElseThrow(() -> new ResourceNotFoundException("Cuenta no encontrada con número: " + numeroCuenta));

        validarPropiedadCuenta(cuenta);
        return new CuentaResponse(cuenta);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CuentaResponse> consultarPorClienteId(Long clienteId) {
        List<Cuenta> cuentas = cuentaRepository.findByClienteId(clienteId);
        if (cuentas.isEmpty()) {
            throw new ResourceNotFoundException("No se encontraron cuentas para el cliente con ID: " + clienteId);
        }
        cuentas.forEach(this::validarPropiedadCuenta);
        return cuentas.stream().map(CuentaResponse::new).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<CuentaResponse> buscarPorEstatus(String estatus) {
        List<Cuenta> cuentas = cuentaRepository.findByEstatusIgnoreCase(estatus);
        if (cuentas.isEmpty()) {
            throw new ResourceNotFoundException("No se encontraron cuentas con el estatus: " + estatus);
        }
        return cuentas.stream().map(CuentaResponse::new).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public CuentaResponse crearCuenta(CuentaRequest request) {
        Cliente cliente = clienteRepository.findById(request.getClienteId())
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con ID: " + request.getClienteId()));

        if (cliente.getActivo() != null && !cliente.getActivo()) {
            throw new ValidationException("No se pueden crear cuentas para clientes inactivos.");
        }

        Cuenta cuenta = new Cuenta();
        cuenta.setCliente(cliente);
        cuenta.setNumeroCuenta(UUID.randomUUID().toString().replaceAll("-", "").substring(0, 10));
        cuenta.setSaldo(new BigDecimal("0.00"));
        cuenta.setEstatus("ACTIVA");

        return new CuentaResponse(cuentaRepository.save(cuenta));
    }

    @Override
    @Transactional
    public CuentaResponse actualizarEstatus(CuentaEstatusUpdateRequest request) {
        return actualizarEstatus(request.getNumeroCuenta(), request.getEstatus());
    }

    @Override
    @Transactional
    public CuentaResponse actualizarEstatus(String numeroCuenta, String estatus) {
        Cuenta cuenta = cuentaRepository.findByNumeroCuenta(numeroCuenta)
                .orElseThrow(() -> new ResourceNotFoundException("Cuenta no encontrada con número: " + numeroCuenta));

        cuenta.setEstatus(estatus.toUpperCase());
        return new CuentaResponse(cuentaRepository.save(cuenta));
    }

    private void validarPropiedadCuenta(Cuenta cuenta) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (esAdmin(auth)) {
            return;
        }
        String correoAutenticado = obtenerCorreoAutenticado(auth);
        if (correoAutenticado == null) {
            throw new UnauthorizedAccessException("Debe iniciar sesión para consultar esta cuenta.");
        }
        if (cuenta.getCliente() == null || cuenta.getCliente().getCorreoElectronico() == null
                || !cuenta.getCliente().getCorreoElectronico().trim().equalsIgnoreCase(correoAutenticado)) {
            throw new UnauthorizedAccessException("No tiene autorización para consultar información de esta cuenta.");
        }
    }

    private boolean esAdmin(Authentication auth) {
        return auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private String obtenerCorreoAutenticado(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null || auth.getName().isBlank()) {
            return null;
        }
        return auth.getName().trim();
    }
}
