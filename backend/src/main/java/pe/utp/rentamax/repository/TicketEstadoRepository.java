package pe.utp.rentamax.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.utp.rentamax.model.TicketEstado;

import java.util.Optional;

public interface TicketEstadoRepository extends JpaRepository<TicketEstado, Integer> {
    Optional<TicketEstado> findByCodigo(String codigo);
}
