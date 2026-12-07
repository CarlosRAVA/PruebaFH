package com.proyecto.servicios.service.sf.Impl;

import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.SesionUsuario;
import com.proyecto.servicios.entity.sf.Usuario;
import com.proyecto.servicios.exceptions.BusinessException;
import com.proyecto.servicios.exceptions.DuplicateResourceException;
import com.proyecto.servicios.exceptions.ResourceNotFoundException;
import com.proyecto.servicios.exceptions.UnauthorizedAccessException;
import com.proyecto.servicios.model.sf.UsuarioCreateRequest;
import com.proyecto.servicios.model.sf.UsuarioEmailRequest;
import com.proyecto.servicios.model.sf.UsuarioResponse;
import com.proyecto.servicios.model.sf.UsuarioSearchRequest;
import com.proyecto.servicios.model.sf.UsuarioStatusRequest;
import com.proyecto.servicios.model.sf.UsuarioUpdateRequest;
import com.proyecto.servicios.repositorys.sf.ClienteRepository;
import com.proyecto.servicios.repositorys.sf.SesionUsuarioRepository;
import com.proyecto.servicios.repositorys.sf.UsuarioRepository;
import com.proyecto.servicios.repositorys.sf.UsuarioSpecification;
import com.proyecto.servicios.service.sf.UsuarioService;
import com.proyecto.servicios.util.DataMaskingUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
public class UsuarioServiceImpl implements UsuarioService {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired(required = false)
    private SesionUsuarioRepository sesionUsuarioRepository;

    @Override
    @Transactional
    public UsuarioResponse crearUsuario(UsuarioCreateRequest request) {
        String correoNormalizado = request.getCorreo().trim().toLowerCase();

        if (usuarioRepository.findByCorreo(correoNormalizado).isPresent()) {
            throw new DuplicateResourceException("El correo electrónico " + correoNormalizado + " ya está registrado en el sistema.");
        }

        boolean esAdminActual = esCallerAdmin();
        String rolSolicitado = (request.getRol() != null && !request.getRol().isBlank())
                ? request.getRol().trim().toUpperCase()
                : "ROLE_USER";

        // Prevención de escalada de privilegios en registro público: solo un ADMIN autenticado puede asignar roles distintos a ROLE_USER.
        if (!esAdminActual && !"ROLE_USER".equals(rolSolicitado)) {
            throw new UnauthorizedAccessException("No tiene autorización para asignar el rol " + rolSolicitado + ".");
        }

        // Prevención de secuestro de cuentas/clientes: solo un ADMIN puede vincular manualmente un usuario a un clienteId existente.
        if (!esAdminActual && request.getClienteId() != null) {
            throw new UnauthorizedAccessException("No tiene autorización para vincular un usuario a un cliente existente.");
        }

        Cliente cliente = null;
        if (request.getClienteId() != null) {
            cliente = clienteRepository.findById(request.getClienteId())
                    .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con ID: " + request.getClienteId()));

            if (cliente.getActivo() != null && !cliente.getActivo()) {
                throw new BusinessException("No es posible vincular un usuario a un cliente inactivo.");
            }

            if (usuarioRepository.existsByClienteId(cliente.getId())) {
                throw new DuplicateResourceException("El cliente con ID " + cliente.getId() + " ya tiene un usuario asociado.");
            }
        }

        Usuario usuario = Usuario.builder()
                .correo(correoNormalizado)
                .password(passwordEncoder.encode(request.getPassword()))
                .cliente(cliente)
                .rol(esAdminActual ? rolSolicitado : "ROLE_USER")
                .activo(true)
                .dobleFactorHabilitado(true)
                .build();

        Usuario guardado = usuarioRepository.save(usuario);
        log.info("Usuario creado exitosamente con ID: {} y correo: {}",
                guardado.getId(), DataMaskingUtils.maskCorreo(guardado.getCorreo()));
        return new UsuarioResponse(guardado);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UsuarioResponse> buscarUsuarios(UsuarioSearchRequest request) {
        Specification<Usuario> spec = UsuarioSpecification.conFiltros(request);
        List<Usuario> usuarios = usuarioRepository.findAll(spec);
        return usuarios.stream().map(UsuarioResponse::new).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public UsuarioResponse consultarPerfil(String correoAutenticado) {
        if (correoAutenticado == null || correoAutenticado.isBlank()) {
            throw new UnauthorizedAccessException("Se requiere autenticación para acceder al perfil.");
        }
        Usuario usuario = usuarioRepository.findByCorreo(correoAutenticado.trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("Usuario autenticado no encontrado en el sistema."));
        return new UsuarioResponse(usuario);
    }

    @Override
    @Transactional
    public UsuarioResponse actualizarUsuario(UsuarioUpdateRequest request, String correoAutenticado) {
        Usuario usuario = null;
        if (request.getCorreo() != null && !request.getCorreo().isBlank()) {
            usuario = usuarioRepository.findByCorreo(request.getCorreo().trim().toLowerCase()).orElse(null);
        }
        if (usuario == null && request.getId() != null) {
            usuario = usuarioRepository.findById(request.getId()).orElse(null);
        }
        if (usuario == null) {
            throw new ResourceNotFoundException("Usuario no encontrado con correo: " + request.getCorreo());
        }

        boolean esAdminSolicitante = validarAutorizacionYVerificarAdmin(usuario, correoAutenticado);
        boolean revocarSesiones = false;

        String nuevoCorreo = request.getNuevoCorreo() != null ? request.getNuevoCorreo().trim().toLowerCase() : null;
        if (nuevoCorreo != null && !nuevoCorreo.equalsIgnoreCase(usuario.getCorreo())) {
            if (usuarioRepository.findByCorreo(nuevoCorreo).isPresent()) {
                throw new DuplicateResourceException("El correo electrónico " + nuevoCorreo + " ya está en uso por otro usuario.");
            }
            usuario.setCorreo(nuevoCorreo);
            revocarSesiones = true;
        }

        if (request.getPassword() != null && !request.getPassword().trim().isEmpty()) {
            usuario.setPassword(passwordEncoder.encode(request.getPassword()));
            revocarSesiones = true;
        }

        if (request.getRol() != null && !request.getRol().trim().isEmpty()) {
            String rolDeseado = request.getRol().trim().toUpperCase();
            if (!rolDeseado.equalsIgnoreCase(usuario.getRol())) {
                if (!esAdminSolicitante) {
                    throw new UnauthorizedAccessException("Solo un administrador puede modificar el rol de un usuario.");
                }
                usuario.setRol(rolDeseado);
                revocarSesiones = true;
            }
        }

        if (request.getClienteId() != null) {
            Long clienteActualId = usuario.getCliente() != null ? usuario.getCliente().getId() : null;
            if (!request.getClienteId().equals(clienteActualId)) {
                if (!esAdminSolicitante) {
                    throw new UnauthorizedAccessException("Solo un administrador puede reasignar el cliente vinculado al usuario.");
                }
                Cliente nuevoCliente = clienteRepository.findById(request.getClienteId())
                        .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con ID: " + request.getClienteId()));
                if (!nuevoCliente.getActivo()) {
                    throw new BusinessException("No es posible asociar el usuario a un cliente inactivo.");
                }
                usuario.setCliente(nuevoCliente);
            }
        }

        Usuario usuarioActualizado = usuarioRepository.save(usuario);
        if (revocarSesiones) {
            revocarSesionesActivas(usuarioActualizado.getId(), "CAMBIO_CREDENCIALES_O_PERFIL");
        }
        log.info("Usuario con ID {} y correo {} actualizado correctamente",
                usuarioActualizado.getId(), DataMaskingUtils.maskCorreo(usuarioActualizado.getCorreo()));
        return new UsuarioResponse(usuarioActualizado);
    }

    @Override
    @Transactional
    public UsuarioResponse cambiarEstatus(UsuarioStatusRequest request, String correoAutenticado) {
        Usuario usuario = null;
        if (request.getCorreo() != null && !request.getCorreo().isBlank()) {
            usuario = usuarioRepository.findByCorreo(request.getCorreo().trim().toLowerCase()).orElse(null);
        }
        if (usuario == null && request.getId() != null) {
            usuario = usuarioRepository.findById(request.getId()).orElse(null);
        }
        if (usuario == null) {
            throw new ResourceNotFoundException("Usuario no encontrado con correo: " + request.getCorreo());
        }

        validarAutorizacionYVerificarAdmin(usuario, correoAutenticado);

        usuario.setActivo(request.getActivo());
        Usuario actualizado = usuarioRepository.save(usuario);
        if (Boolean.FALSE.equals(actualizado.getActivo())) {
            revocarSesionesActivas(actualizado.getId(), "USUARIO_DESACTIVADO");
        }
        log.info("Estatus de usuario {} actualizado a activo={}",
                DataMaskingUtils.maskCorreo(actualizado.getCorreo()), actualizado.getActivo());
        return new UsuarioResponse(actualizado);
    }

    @Override
    @Transactional
    public void bajaLogica(UsuarioEmailRequest request, String correoAutenticado) {
        Usuario usuario = usuarioRepository.findByCorreo(request.getCorreo().trim().toLowerCase())
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado con correo: " + request.getCorreo()));

        validarAutorizacionYVerificarAdmin(usuario, correoAutenticado);

        usuario.setActivo(false);
        usuarioRepository.save(usuario);
        revocarSesionesActivas(usuario.getId(), "BAJA_LOGICA_USUARIO");
        log.info("Baja lógica aplicada al usuario: {}", DataMaskingUtils.maskCorreo(usuario.getCorreo()));
    }

    private boolean validarAutorizacionYVerificarAdmin(Usuario targetUser, String correoAutenticado) {
        // Fail-closed: nunca permitir modificar o dar de baja un usuario sin identidad autenticada.
        if (correoAutenticado == null || correoAutenticado.isBlank()) {
            throw new UnauthorizedAccessException("Se requiere autenticación para realizar esta operación.");
        }

        if (esCallerAdmin()) {
            return true;
        }

        if (correoAutenticado.trim().equalsIgnoreCase(targetUser.getCorreo())) {
            return false;
        }

        Usuario solicitante = usuarioRepository.findByCorreo(correoAutenticado.trim().toLowerCase()).orElse(null);
        if (solicitante != null && "ROLE_ADMIN".equalsIgnoreCase(solicitante.getRol())) {
            return true;
        }

        throw new UnauthorizedAccessException("No tiene autorización para acceder o modificar los datos de este usuario.");
    }

    private boolean esCallerAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private void revocarSesionesActivas(Long usuarioId, String motivo) {
        if (sesionUsuarioRepository == null || usuarioId == null) {
            return;
        }
        List<SesionUsuario> activas = sesionUsuarioRepository.findByUsuarioIdAndActivaTrue(usuarioId);
        if (activas == null || activas.isEmpty()) {
            return;
        }
        LocalDateTime ahora = LocalDateTime.now();
        for (SesionUsuario sesion : activas) {
            sesion.setActiva(false);
            sesion.setFechaCierre(ahora);
            sesion.setMotivoCierre(motivo);
            sesionUsuarioRepository.save(sesion);
        }
    }
}
