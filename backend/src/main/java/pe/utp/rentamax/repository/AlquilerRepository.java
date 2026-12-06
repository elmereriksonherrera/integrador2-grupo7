package pe.utp.rentamax.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.utp.rentamax.model.Alquiler;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AlquilerRepository extends JpaRepository<Alquiler, Integer> {

    /** Una sola consulta con JOIN para equipo, categoria, cliente, usuario y devolucion (sin N+1). */
    @EntityGraph(attributePaths = {"equipo", "equipo.categoria", "cliente", "usuario", "devolucion"})
    List<Alquiler> findAllByOrderByIdDesc();

    @EntityGraph(attributePaths = {"equipo", "equipo.categoria", "cliente", "usuario", "devolucion"})
    Optional<Alquiler> findWithDetalleById(Integer id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Alquiler a where a.id = :id")
    Optional<Alquiler> findByIdParaActualizar(@Param("id") Integer id);

    /** ¿Hay otro alquiler vigente del mismo equipo que se cruce con las fechas pedidas? */
    @Query("""
           select count(a) > 0 from Alquiler a
           where a.equipo.id = :equipoId and a.estado in :estados
             and a.fechaInicio <= :fin and :inicio <= a.fechaPactadaDevolucion
           """)
    boolean existeCruce(@Param("equipoId") Integer equipoId, @Param("inicio") LocalDate inicio,
                        @Param("fin") LocalDate fin, @Param("estados") Collection<String> estados);
}
