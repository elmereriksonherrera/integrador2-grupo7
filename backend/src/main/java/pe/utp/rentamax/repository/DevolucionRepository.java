package pe.utp.rentamax.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.utp.rentamax.model.Devolucion;

public interface DevolucionRepository extends JpaRepository<Devolucion, Integer> { }
