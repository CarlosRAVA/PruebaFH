package com.proyecto.servicios.service.sf.Impl;

import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.entity.sf.Domicilio;
import com.proyecto.servicios.entity.sf.SesionUsuario;
import com.proyecto.servicios.entity.sf.Usuario;
import com.proyecto.servicios.exceptions.DuplicateResourceException;
import com.proyecto.servicios.exceptions.ResourceNotFoundException;
import com.proyecto.servicios.exceptions.UnauthorizedAccessException;
import com.proyecto.servicios.exceptions.ValidationException;
import com.proyecto.servicios.model.sf.ClienteEmailRequest;
import com.proyecto.servicios.model.sf.ClienteRequest;
import com.proyecto.servicios.model.sf.ClienteResponse;
import com.proyecto.servicios.model.sf.ClienteSearchRequest;
import com.proyecto.servicios.model.sf.ClienteUpdateRequest;
import com.proyecto.servicios.repositorys.sf.ClienteSpecification;
import com.proyecto.servicios.entity.sf.CatPais;
import com.proyecto.servicios.entity.sf.CatEstado;
import com.proyecto.servicios.entity.sf.CatCodigoPostal;
import com.proyecto.servicios.repositorys.sf.CatPaisRepository;
import com.proyecto.servicios.repositorys.sf.CatEstadoRepository;
import com.proyecto.servicios.repositorys.sf.CatCodigoPostalRepository;
import com.proyecto.servicios.repositorys.sf.ClienteRepository;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.repositorys.sf.SesionUsuarioRepository;
import com.proyecto.servicios.repositorys.sf.UsuarioRepository;
import com.proyecto.servicios.service.sf.ClienteService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ClienteServiceImpl implements ClienteService {

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private CuentaRepository cuentaRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CatPaisRepository catPaisRepository;

    @Autowired
    private CatEstadoRepository catEstadoRepository;

    @Autowired
    private CatCodigoPostalRepository catCodigoPostalRepository;

    @Autowired(required = false)
    private SesionUsuarioRepository sesionUsuarioRepository;

    @Override
    @Transactional
    public ClienteResponse registrarCliente(ClienteRequest request) {
        validarEdad(request.getFechaNacimiento());
        String correoNormalizado = request.getCorreoElectronico().trim().toLowerCase();
        if (clienteRepository.findByCurp(request.getCurp()).isPresent()) {
            throw new DuplicateResourceException("La CURP ya está registrada.");
        }
        if (clienteRepository.findByRfc(request.getRfc()).isPresent()) {
            throw new DuplicateResourceException("El RFC ya está registrado.");
        }
        if (clienteRepository.findByCorreoElectronico(correoNormalizado).isPresent()
                || usuarioRepository.findByCorreo(correoNormalizado).isPresent()) {
            throw new DuplicateResourceException("El correo electrónico ya está registrado.");
        }

        Cliente cliente = new Cliente();
        cliente.setNombre(request.getNombre());
        cliente.setSegundoNombre(request.getSegundoNombre());
        cliente.setApellidoPaterno(request.getApellidoPaterno());
        cliente.setApellidoMaterno(request.getApellidoMaterno());
        cliente.setFechaNacimiento(request.getFechaNacimiento());
        cliente.setCurp(request.getCurp());
        cliente.setRfc(request.getRfc());
        cliente.setSexo(request.getSexo());
        CatPais pais = catPaisRepository.findById(request.getPaisNacionalidadId())
                .orElseThrow(() -> new ResourceNotFoundException("País no encontrado con id: " + request.getPaisNacionalidadId()));
        cliente.setPaisNacionalidad(pais);
        cliente.setEstadoCivil(request.getEstadoCivil());
        cliente.setCorreoElectronico(correoNormalizado);
        cliente.setTelefonoMovil(request.getTelefonoMovil());
        cliente.setTelefonoAlternativo(request.getTelefonoAlternativo());
        cliente.setOcupacion(request.getOcupacion());
        cliente.setEmpresa(request.getEmpresa());
        cliente.setIngresoMensual(request.getIngresoMensual());
        cliente.setActivo(true);

        Domicilio domicilio = new Domicilio();
        domicilio.setCliente(cliente);
        domicilio.setCalle(request.getDomicilio().getCalle());
        domicilio.setNumeroExterior(request.getDomicilio().getNumeroExterior());
        domicilio.setNumeroInterior(request.getDomicilio().getNumeroInterior());
        domicilio.setColonia(request.getDomicilio().getColonia());
        domicilio.setMunicipio(request.getDomicilio().getMunicipio());
        CatEstado estado = catEstadoRepository.findById(request.getDomicilio().getEstadoId())
                .orElseThrow(() -> new ResourceNotFoundException("Estado no encontrado con id: " + request.getDomicilio().getEstadoId()));
        domicilio.setEstado(estado);

        CatCodigoPostal cp = catCodigoPostalRepository.findByCodigo(request.getDomicilio().getCodigoPostal())
                .orElseGet(() -> {
                    CatCodigoPostal nuevoCp = new CatCodigoPostal();
                    nuevoCp.setCodigo(request.getDomicilio().getCodigoPostal());
                    return catCodigoPostalRepository.save(nuevoCp);
                });
        domicilio.setCodigoPostal(cp);

        cliente.setDomicilio(domicilio);
        
        Cliente savedCliente = clienteRepository.save(cliente);

        Cuenta cuenta = new Cuenta();
        cuenta.setCliente(savedCliente);
        cuenta.setNumeroCuenta(UUID.randomUUID().toString().replaceAll("-", "").substring(0, 10));
        cuenta.setSaldo(new BigDecimal("1000.00"));
        cuenta.setEstatus("ACTIVA");
        cuentaRepository.save(cuenta);

        Usuario usuario = new Usuario();
        usuario.setCliente(savedCliente);
        usuario.setCorreo(correoNormalizado);
        usuario.setPassword(passwordEncoder.encode(request.getPassword()));
        usuario.setRol("ROLE_USER");
        usuario.setActivo(true);
        usuario.setDobleFactorHabilitado(true);
        usuarioRepository.save(usuario);

        return new ClienteResponse(savedCliente);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClienteResponse> consultarTodos() {
        return clienteRepository.findAll().stream().map(ClienteResponse::new).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public ClienteResponse consultarPorId(Long id) {
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con id: " + id));
        return new ClienteResponse(cliente);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClienteResponse> buscarPorNombre(String nombre) {
        List<Cliente> clientes = clienteRepository.findByNombreContainingIgnoreCase(nombre);
        if (clientes.isEmpty()) {
            throw new ResourceNotFoundException("No se encontraron clientes con el nombre: " + nombre);
        }
        return clientes.stream().map(ClienteResponse::new).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClienteResponse> buscarPorApellidoPaterno(String apellidoPaterno) {
        List<Cliente> clientes = clienteRepository.findByApellidoPaternoContainingIgnoreCase(apellidoPaterno);
        if (clientes.isEmpty()) {
            throw new ResourceNotFoundException("No se encontraron clientes con el apellido paterno: " + apellidoPaterno);
        }
        return clientes.stream().map(ClienteResponse::new).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClienteResponse> buscarPorApellidoMaterno(String apellidoMaterno) {
        List<Cliente> clientes = clienteRepository.findByApellidoMaternoContainingIgnoreCase(apellidoMaterno);
        if (clientes.isEmpty()) {
            throw new ResourceNotFoundException("No se encontraron clientes con el apellido materno: " + apellidoMaterno);
        }
        return clientes.stream().map(ClienteResponse::new).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public ClienteResponse consultarPorCurp(String curp) {
        Cliente cliente = clienteRepository.findByCurp(curp)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con CURP: " + curp));
        return new ClienteResponse(cliente);
    }

    @Override
    @Transactional(readOnly = true)
    public ClienteResponse consultarPorRfc(String rfc) {
        Cliente cliente = clienteRepository.findByRfc(rfc)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con RFC: " + rfc));
        return new ClienteResponse(cliente);
    }

    @Override
    @Transactional(readOnly = true)
    public ClienteResponse consultarPorCorreo(String correo) {
        Cliente cliente = clienteRepository.findByCorreoElectronico(correo)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con correo: " + correo));
        return new ClienteResponse(cliente);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClienteResponse> consultarActivos() {
        return clienteRepository.findByActivoTrue().stream().map(ClienteResponse::new).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClienteResponse> consultarPorRangoFechas(java.time.LocalDateTime start, java.time.LocalDateTime end) {
        return clienteRepository.findByFechaCreacionBetween(start, end).stream().map(ClienteResponse::new).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ClienteResponse actualizarParcial(Long id, ClienteUpdateRequest request) {
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con id: " + id));
        return aplicarActualizacion(cliente, request);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClienteResponse> buscarClientes(ClienteSearchRequest request) {
        return clienteRepository.findAll(ClienteSpecification.conFiltros(request))
                .stream().map(ClienteResponse::new).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ClienteResponse actualizarCliente(ClienteUpdateRequest request) {
        Cliente cliente = null;
        if (request.getCorreoElectronico() != null && !request.getCorreoElectronico().isBlank()) {
            cliente = clienteRepository.findByCorreoElectronico(request.getCorreoElectronico().trim().toLowerCase()).orElse(null);
        }
        if (cliente == null && request.getId() != null) {
            cliente = clienteRepository.findById(request.getId()).orElse(null);
        }
        if (cliente == null) {
            throw new ResourceNotFoundException("Cliente no encontrado con el correo: " + request.getCorreoElectronico());
        }
        validarPropiedadCliente(cliente);
        return aplicarActualizacion(cliente, request);
    }

    @Override
    @Transactional
    public void bajaLogica(ClienteEmailRequest request) {
        Cliente cliente = clienteRepository.findByCorreoElectronico(request.getCorreoElectronico().trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con el correo: " + request.getCorreoElectronico()));
        validarPropiedadCliente(cliente);
        bajaLogica(cliente.getId());
    }

    @Override
    @Transactional
    public void bajaLogica(Long id) {
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con id: " + id));
        validarPropiedadCliente(cliente);
        cliente.setActivo(false);
        clienteRepository.save(cliente);

        // Desactivar usuario y revocar sesiones activas inmediatamente
        usuarioRepository.findByCorreo(cliente.getCorreoElectronico()).ifPresent(usuario -> {
            usuario.setActivo(false);
            usuarioRepository.save(usuario);
            if (sesionUsuarioRepository != null) {
                List<SesionUsuario> activas = sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(usuario.getId());
                if (activas != null) {
                    LocalDateTime ahora = LocalDateTime.now();
                    for (SesionUsuario s : activas) {
                        s.setActiva(false);
                        s.setFechaCierre(ahora);
                        s.setMotivoCierre("BAJA_LOGICA_CLIENTE");
                        sesionUsuarioRepository.save(s);
                    }
                }
            }
        });

        // Desactivar cuentas asociadas
        List<Cuenta> cuentas = cuentaRepository.findByClienteId(id);
        for (Cuenta cuenta : cuentas) {
            cuenta.setEstatus("INACTIVA");
            cuentaRepository.save(cuenta);
        }
    }

    private void validarPropiedadCliente(Cliente cliente) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null || auth.getName().isBlank()) {
            throw new UnauthorizedAccessException("Debe iniciar sesión para modificar los datos del cliente.");
        }
        boolean esAdmin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (esAdmin) {
            return;
        }
        if (cliente.getCorreoElectronico() == null
                || !cliente.getCorreoElectronico().trim().equalsIgnoreCase(auth.getName().trim())) {
            throw new UnauthorizedAccessException("No tiene autorización para modificar o dar de baja a otro cliente.");
        }
    }

    private ClienteResponse aplicarActualizacion(Cliente cliente, ClienteUpdateRequest request) {
        if (request.getNombre() != null) cliente.setNombre(request.getNombre());
        if (request.getSegundoNombre() != null) cliente.setSegundoNombre(request.getSegundoNombre());
        if (request.getApellidoPaterno() != null) cliente.setApellidoPaterno(request.getApellidoPaterno());
        if (request.getApellidoMaterno() != null) cliente.setApellidoMaterno(request.getApellidoMaterno());
        if (request.getFechaNacimiento() != null) {
            validarEdad(request.getFechaNacimiento());
            cliente.setFechaNacimiento(request.getFechaNacimiento());
        }
        if (request.getSexo() != null) cliente.setSexo(request.getSexo());
        if (request.getPaisNacionalidadId() != null) {
            CatPais pais = catPaisRepository.findById(request.getPaisNacionalidadId())
                    .orElseThrow(() -> new ResourceNotFoundException("País no encontrado con id: " + request.getPaisNacionalidadId()));
            cliente.setPaisNacionalidad(pais);
        }
        if (request.getEstadoCivil() != null) cliente.setEstadoCivil(request.getEstadoCivil());
        String nuevoCorreo = request.getNuevoCorreoElectronico() != null ? request.getNuevoCorreoElectronico() : request.getCorreoElectronico();
        if (nuevoCorreo != null && !nuevoCorreo.equalsIgnoreCase(cliente.getCorreoElectronico())) {
            if (clienteRepository.findByCorreoElectronico(nuevoCorreo).isPresent()) {
                throw new DuplicateResourceException("El correo electrónico ya está registrado.");
            }
            cliente.setCorreoElectronico(nuevoCorreo);
        }
        if (request.getTelefonoMovil() != null) cliente.setTelefonoMovil(request.getTelefonoMovil());
        if (request.getTelefonoAlternativo() != null) cliente.setTelefonoAlternativo(request.getTelefonoAlternativo());
        if (request.getOcupacion() != null) cliente.setOcupacion(request.getOcupacion());
        if (request.getEmpresa() != null) cliente.setEmpresa(request.getEmpresa());
        if (request.getIngresoMensual() != null) {
            if (request.getIngresoMensual().compareTo(BigDecimal.ZERO) <= 0) {
                 throw new ValidationException("Ingreso mensual debe ser mayor a cero.");
            }
            cliente.setIngresoMensual(request.getIngresoMensual());
        }

        if (request.getDomicilio() != null) {
            Domicilio d = cliente.getDomicilio();
            if (d == null) {
                d = new Domicilio();
                d.setCliente(cliente);
                cliente.setDomicilio(d);
            }
            if (request.getDomicilio().getCalle() != null) d.setCalle(request.getDomicilio().getCalle());
            if (request.getDomicilio().getNumeroExterior() != null) d.setNumeroExterior(request.getDomicilio().getNumeroExterior());
            if (request.getDomicilio().getNumeroInterior() != null) d.setNumeroInterior(request.getDomicilio().getNumeroInterior());
            if (request.getDomicilio().getColonia() != null) d.setColonia(request.getDomicilio().getColonia());
            if (request.getDomicilio().getMunicipio() != null) d.setMunicipio(request.getDomicilio().getMunicipio());
            if (request.getDomicilio().getEstadoId() != null) {
                CatEstado estado = catEstadoRepository.findById(request.getDomicilio().getEstadoId())
                        .orElseThrow(() -> new ResourceNotFoundException("Estado no encontrado con id: " + request.getDomicilio().getEstadoId()));
                d.setEstado(estado);
            }
            if (request.getDomicilio().getCodigoPostal() != null) {
                CatCodigoPostal cp = catCodigoPostalRepository.findByCodigo(request.getDomicilio().getCodigoPostal())
                        .orElseGet(() -> {
                            CatCodigoPostal nuevoCp = new CatCodigoPostal();
                            nuevoCp.setCodigo(request.getDomicilio().getCodigoPostal());
                            return catCodigoPostalRepository.save(nuevoCp);
                        });
                d.setCodigoPostal(cp);
            }
        }

        return new ClienteResponse(clienteRepository.save(cliente));
    }

    private void validarEdad(LocalDate fechaNacimiento) {
        if (fechaNacimiento == null) throw new ValidationException("Fecha de nacimiento es requerida.");
        if (Period.between(fechaNacimiento, LocalDate.now()).getYears() < 18) {
            throw new ValidationException("El cliente debe ser mayor de edad.");
        }
    }
}
