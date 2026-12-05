package pe.utp.rentamax.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.utp.rentamax.model.Cliente;

import java.util.Optional;

public interface ClienteRepository extends JpaRepository<Cliente, Integer> {
    /** Busca por el indice ciego (HMAC del DNI): no hace falta descifrar para saber si el cliente existe. */
    Optional<Cliente> findByDocumentoHash(String documentoHash);
}
