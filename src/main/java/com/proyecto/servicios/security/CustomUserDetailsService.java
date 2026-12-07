package com.proyecto.servicios.security;

import com.proyecto.servicios.entity.sf.Usuario;
import com.proyecto.servicios.repositorys.sf.UsuarioRepository;
import com.proyecto.servicios.util.DataMaskingUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        Usuario usuario = usuarioRepository.findByCorreo(username != null ? username.trim().toLowerCase() : "")
                .orElseThrow(() -> new UsernameNotFoundException(
                        "Usuario no encontrado: " + DataMaskingUtils.maskCorreo(username)));

        if (Boolean.FALSE.equals(usuario.getActivo())) {
            throw new UsernameNotFoundException("El usuario se encuentra inactivo.");
        }

        if (usuario.getBloqueadoHasta() != null && usuario.getBloqueadoHasta().isAfter(LocalDateTime.now())) {
            throw new UsernameNotFoundException("El usuario se encuentra bloqueado temporalmente.");
        }

        String rol = (usuario.getRol() != null && !usuario.getRol().isBlank()) ? usuario.getRol() : "ROLE_USER";
        List<SimpleGrantedAuthority> authorities = List.of(new SimpleGrantedAuthority(rol));

        return new User(usuario.getCorreo(), usuario.getPassword(), authorities);
    }
}
