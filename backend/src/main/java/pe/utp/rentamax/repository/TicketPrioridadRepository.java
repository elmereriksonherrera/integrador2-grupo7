package pe.utp.rentamax.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.utp.rentamax.model.TicketPrioridad;

import java.util.Optional;

public interface TicketPrioridadRepository extends JpaRepository<TicketPrioridad, Integer> {
    Optional<TicketPrioridad> findByCodigo(String codigo);
}
