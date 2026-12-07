package com.proyecto.servicios.repositorys.sf;

import com.proyecto.servicios.entity.sf.Codigo2FA;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface Codigo2FARepository extends JpaRepository<Codigo2FA, Long> {

    @EntityGraph(attributePaths = {"usuario", "usuario.cliente"})
    Optional<Codigo2FA> findByDesafioId(String desafioId);

    long countByUsuarioIdAndFechaCreacionAfter(Long usuarioId, LocalDateTime desde);
}
