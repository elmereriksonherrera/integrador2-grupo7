package pe.utp.rentamax.dto;

import jakarta.validation.constraints.*;

/** Formulario de la mesa de ayuda (Help Desk): cualquier usuario autenticado reporta un incidente. */
public record TicketRequest(
        @NotBlank(message = "El titulo es obligatorio")
        @Size(min = 5, max = 120, message = "El titulo debe tener entre 5 y 120 caracteres")
        @Pattern(regexp = "^[^<>`]*$", message = "El titulo contiene caracteres no permitidos")
        String titulo,

        @NotBlank(message = "Describa el problema")
        @Size(min = 10, max = 1000, message = "La descripcion debe tener entre 10 y 1000 caracteres")
        @Pattern(regexp = "^[^<>`]*$", message = "La descripcion contiene caracteres no permitidos")
        String descripcion,

        @NotBlank(message = "Indique el modulo afectado")
        @Pattern(regexp = "^(Login|Inventario|Alquileres|Devoluciones|Dashboard|Infraestructura|Otro)$",
                 message = "Modulo invalido")
        String modulo,

        @NotBlank(message = "Indique el impacto")
        @Pattern(regexp = "^(ALTO|MEDIO|BAJO)$", message = "Impacto invalido (ALTO, MEDIO o BAJO)")
        String impacto,

        @NotBlank(message = "Indique la urgencia")
        @Pattern(regexp = "^(ALTA|MEDIA|BAJA)$", message = "Urgencia invalida (ALTA, MEDIA o BAJA)")
        String urgencia
) { }
