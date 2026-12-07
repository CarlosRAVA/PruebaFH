package com.proyecto.servicios.repositorys.sf;

import com.proyecto.servicios.entity.sf.CodigoRecuperacion2FA;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CodigoRecuperacion2FARepository extends JpaRepository<CodigoRecuperacion2FA, Long> {

    List<CodigoRecuperacion2FA> findByUsuarioIdAndUsadoFalse(Long usuarioId);

    void deleteByUsuarioId(Long usuarioId);
}

