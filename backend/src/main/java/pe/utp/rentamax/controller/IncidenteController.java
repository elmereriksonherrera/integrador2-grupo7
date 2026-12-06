package pe.utp.rentamax.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import pe.utp.rentamax.dto.TicketRequest;
import pe.utp.rentamax.dto.TicketResponse;
import pe.utp.rentamax.dto.TicketUpdateRequest;
import pe.utp.rentamax.dto.UsuarioResponse;
import pe.utp.rentamax.service.TicketService;

import java.net.URI;
import java.util.List;

/**
 * Mesa de ayuda / Gestion de incidentes.
 *  - Cualquier usuario autenticado reporta (POST) y ve SUS tickets.
 *  - SUPERVISOR y ADMINISTRADOR (soporte N2/N3) ven todos, asignan, cambian estado y registran la solucion.
 */
@RestController
@RequestMapping("/api/incidentes")
public class IncidenteController {

    private final TicketService ticketService;

    public IncidenteController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    static boolean esGestor(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a ->
                a.getAuthority().equals("ROLE_ADMINISTRADOR") || a.getAuthority().equals("ROLE_SUPERVISOR"));
    }

    @GetMapping
    public List<TicketResponse> listar(Authentication auth) {
        return ticketService.listar(auth.getName(), esGestor(auth));
    }

    @GetMapping("/{id}")
    public TicketResponse obtener(@PathVariable Integer id, Authentication auth) {
        return ticketService.obtener(id, auth.getName(), esGestor(auth));
    }

    @PostMapping
    public ResponseEntity<TicketResponse> crear(@Valid @RequestBody TicketRequest req, Authentication auth) {
        TicketResponse t = ticketService.crear(req, auth.getName());
        return ResponseEntity.created(URI.create("/api/incidentes/" + t.id())).body(t);
    }

    @PutMapping("/{id}")
    public TicketResponse actualizar(@PathVariable Integer id, @Valid @RequestBody TicketUpdateRequest req,
                                     Authentication auth) {
        return ticketService.actualizar(id, req, auth.getName(), esGestor(auth));
    }

    @PreAuthorize("hasAnyRole('ADMINISTRADOR','SUPERVISOR')")
    @GetMapping("/soporte")
    public List<UsuarioResponse> soporte() {
        return ticketService.personalDeSoporte();
    }
}
