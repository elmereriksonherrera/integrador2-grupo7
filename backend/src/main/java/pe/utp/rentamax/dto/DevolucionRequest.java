package pe.utp.rentamax.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DevolucionRequest(
        @NotBlank(message = "Seleccione el estado del equipo")
        @Pattern(regexp = "^(BUENO|DANADO|PERDIDO)$", message = "Condicion invalida (BUENO, DANADO o PERDIDO)")
        String condicion,

        @Size(max = 255, message = "Maximo 255 caracteres")
        @Pattern(regexp = "^[^<>\"'`]*$", message = "Las observaciones contienen caracteres no permitidos")
        String observaciones
) { }
