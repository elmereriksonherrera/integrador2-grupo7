package pe.utp.rentamax.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import pe.utp.rentamax.dto.AlquilerRequest;
import pe.utp.rentamax.dto.AlquilerResponse;
import pe.utp.rentamax.dto.DevolucionRequest;
import pe.utp.rentamax.service.AlquilerService;

import java.net.URI;
import java.util.List;

/**
 * Alquileres y devoluciones (los tres roles operan). El DNI del cliente se devuelve completo solo si el
 * token trae el permiso VER_DOC_COMPLETO (columna permisos_ver_doc_completo de la tabla rol).
 */
@RestController
@RequestMapping("/api/alquileres")
public class AlquilerController {

    private final AlquilerService alquilerService;

    public AlquilerController(AlquilerService alquilerService) {
        this.alquilerService = alquilerService;
    }

    static boolean verDocCompleto(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("PERM_VER_DOC_COMPLETO"));
    }

    @GetMapping
    public List<AlquilerResponse> listar(Authentication auth) {
        return alquilerService.listar(verDocCompleto(auth));
    }

    @GetMapping("/{id}")
    public AlquilerResponse obtener(@PathVariable Integer id, Authentication auth) {
        return alquilerService.obtener(id, verDocCompleto(auth));
    }

    @PostMapping
    public ResponseEntity<AlquilerResponse> crear(@Valid @RequestBody AlquilerRequest req, Authentication auth) {
        AlquilerResponse creado = alquilerService.crear(req, auth.getName(), verDocCompleto(auth));
        return ResponseEntity.created(URI.create("/api/alquileres/" + creado.id())).body(creado);
    }

    @PostMapping("/{id}/devolucion")
    public AlquilerResponse devolver(@PathVariable Integer id, @Valid @RequestBody DevolucionRequest req,
                                     Authentication auth) {
        return alquilerService.devolver(id, req, verDocCompleto(auth));
    }
}
