package pe.utp.rentamax.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Gestion del ticket: asignar, cambiar de estado, registrar solucion o comentario. Todo opcional. */
public record TicketUpdateRequest(
        @Pattern(regexp = "^(ABIERTO|EN_PROGRESO|RESUELTO|CERRADO)$", message = "Estado invalido")
        String estado,

        Integer asignadoAId,

        @Size(max = 1000, message = "Maximo 1000 caracteres")
        @Pattern(regexp = "^[^<>`]*$", message = "La solucion contiene caracteres no permitidos")
        String solucion,

        @Size(max = 500, message = "Maximo 500 caracteres")
        @Pattern(regexp = "^[^<>`]*$", message = "El comentario contiene caracteres no permitidos")
        String comentario
) { }
