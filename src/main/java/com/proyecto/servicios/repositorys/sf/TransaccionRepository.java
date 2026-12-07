package com.proyecto.servicios.repositorys.sf;

import com.proyecto.servicios.entity.sf.EstadoTransaccion;
import com.proyecto.servicios.entity.sf.Transaccion;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface TransaccionRepository extends JpaRepository<Transaccion, Long>, JpaSpecificationExecutor<Transaccion> {

    @EntityGraph(attributePaths = {"cuenta", "cuenta.cliente"})
    Optional<Transaccion> findByClaveIdempotencia(String claveIdempotencia);

    @EntityGraph(attributePaths = {"cuenta", "cuenta.cliente"})
    Optional<Transaccion> findByFolio(String folio);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transaccion t WHERE t.folio = :folio")
    Optional<Transaccion> findByFolioWithLock(@Param("folio") String folio);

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

    Page<Transaccion> findByCuentaClienteCorreoElectronicoIgnoreCaseAndEstatusInOrderByFechaCreacionDesc(
            String correoElectronico,
            Collection<EstadoTransaccion> estatusList,
            Pageable pageable
    );

    Page<Transaccion> findByNumeroCuentaAndEstatusInOrderByFechaCreacionDesc(
            String numeroCuenta,
            Collection<EstadoTransaccion> estatusList,
            Pageable pageable
    );

    Page<Transaccion> findByEstatusInOrderByFechaCreacionDesc(
            Collection<EstadoTransaccion> estatusList,
            Pageable pageable
    );
}
