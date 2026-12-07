package com.proyecto.servicios.repositorys.sf;

import com.proyecto.servicios.entity.sf.SesionUsuario;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SesionUsuarioRepository extends JpaRepository<SesionUsuario, Long> {

    @EntityGraph(attributePaths = {"usuario"})
    Optional<SesionUsuario> findBySessionId(String sessionId);

    List<SesionUsuario> findByUsuarioIdAndActivaTrue(Long usuarioId);
}
