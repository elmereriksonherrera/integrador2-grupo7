package pe.utp.rentamax.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.utp.rentamax.model.Ticket;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Integer> {

    @EntityGraph(attributePaths = {"reportadoPor", "asignadoA"})
    List<Ticket> findAllByOrderByIdDesc();

    /** El OPERADOR solo ve sus propios tickets (filtro por usuario en el servidor, no en el front). */
    @EntityGraph(attributePaths = {"reportadoPor", "asignadoA"})
    List<Ticket> findByReportadoPorCorreoOrderByIdDesc(String correo);

    @EntityGraph(attributePaths = {"reportadoPor", "asignadoA", "historial"})
    Optional<Ticket> findWithHistorialById(Integer id);

    /** Deduplicacion de alertas: ticket aun abierto con la misma clave (alertname + instancia). */
    Optional<Ticket> findFirstByAlertaClaveAndEstadoCodigoInOrderByIdDesc(String alertaClave, Collection<String> estados);

    @Query("select count(t) from Ticket t where t.estado.codigo in :estados")
    long contarPorEstados(@Param("estados") Collection<String> estados);
}
