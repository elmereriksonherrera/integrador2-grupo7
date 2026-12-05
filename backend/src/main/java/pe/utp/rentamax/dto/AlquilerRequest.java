package pe.utp.rentamax.dto;

import jakarta.validation.constraints.*;

import java.time.LocalDate;

/** Registro de un alquiler desde el front. El total y los dias los calcula el SERVIDOR, no el navegador. */
public record AlquilerRequest(
        @NotNull(message = "Seleccione un equipo")
        Integer equipoId,

        @NotBlank(message = "El nombre del cliente es obligatorio")
        @Size(max = 150, message = "Maximo 150 caracteres")
        @Pattern(regexp = "^[\\p{L} .'-]+$", message = "El nombre solo puede tener letras y espacios")
        String clienteNombre,

        @NotBlank(message = "El DNI es obligatorio")
        @Pattern(regexp = "^\\d{8}$", message = "El DNI debe tener 8 digitos")
        String clienteDni,

        @NotNull(message = "Indique la fecha de inicio")
        LocalDate inicio,

        @NotNull(message = "Indique la fecha de fin")
        LocalDate fin
) { }
