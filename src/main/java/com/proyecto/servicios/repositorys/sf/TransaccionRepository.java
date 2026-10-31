package com.proyecto.servicios.repositorys.sf;

import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface TransaccionRepository extends JpaRepository<Transaccion, Long>, JpaSpecificationExecutor<Transaccion> {

    Optional<Transaccion> findByClaveIdempotencia(String claveIdempotencia);

    Optional<Transaccion> findByFolio(String folio);

    List<Transaccion> findByNumeroCuenta(String numeroCuenta);

    List<Transaccion> findByEstatus(EstadoTransaccion estatus);

    Optional<Transaccion> findFirstByNumeroCuentaAndIdServicioAndIdProductoAndReferenciaAndMontoAndEstatusIn(
            String numeroCuenta,
            String idServicio,
            String idProducto,
            String referencia,
            BigDecimal monto,
            Collection<EstadoTransaccion> estatusList
    );
}
