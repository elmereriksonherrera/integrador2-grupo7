package pe.utp.rentamax.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.utp.rentamax.model.Equipo;

import java.util.List;
import java.util.Optional;

public interface EquipoRepository extends JpaRepository<Equipo, Integer> {
    boolean existsByCodigo(String codigo);
    boolean existsByCodigoAndIdNot(String codigo, Integer id);
    // @EntityGraph trae la categoria con un JOIN en la misma consulta: evita el problema N+1
    // (1 consulta para los equipos + 1 por cada categoria distinta).
    @EntityGraph(attributePaths = "categoria")
    List<Equipo> findByEstadoOrderByCodigo(String estado);

    @EntityGraph(attributePaths = "categoria")
    List<Equipo> findAllByOrderByCodigo();

    /**
     * SELECT ... FOR UPDATE: bloquea la fila del equipo mientras dura la transaccion del alquiler.
     * Si dos operadores alquilan el mismo equipo al mismo tiempo, el segundo espera y luego ve que
     * ya no esta DISPONIBLE (evita la doble reserva bajo concurrencia).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Equipo e where e.id = :id")
    Optional<Equipo> findByIdParaActualizar(@Param("id") Integer id);
}
