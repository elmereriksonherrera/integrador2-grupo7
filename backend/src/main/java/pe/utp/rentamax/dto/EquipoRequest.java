package pe.utp.rentamax.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/**
 * DTO de entrada para crear/actualizar un equipo. Las anotaciones validan en el back-end
 * (defensa contra XSS e inyecciones): si algo no cumple, se responde 400 antes de tocar la BD.
 * v2: el codigo es opcional (si no llega, el servidor genera EQ-NNN), se agrega la tarifa diaria
 * y el estado/stock toman valores por defecto (DISPONIBLE, 1, 0).
 */
public record EquipoRequest(
        @Pattern(regexp = "^[A-Z]{2,4}-\\d{3,6}$", message = "Formato de codigo invalido (ej. EQ-001)")
        String codigo,

        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 100, message = "Maximo 100 caracteres")
        @Pattern(regexp = "^[\\p{L}\\p{N} .,'()/%+-]+$", message = "El nombre contiene caracteres no permitidos")
        String nombre,

        @NotNull(message = "La categoria es obligatoria")
        Integer categoriaId,

        @Pattern(regexp = "^(DISPONIBLE|ALQUILADO|MANTENIMIENTO|BAJA)$",
                 message = "Estado invalido (DISPONIBLE, ALQUILADO, MANTENIMIENTO o BAJA)")
        String estado,

        @Min(value = 0, message = "El stock no puede ser negativo")
        Integer stockDisponible,

        @Min(value = 0, message = "El stock minimo no puede ser negativo")
        Integer stockMinimo,

        @DecimalMin(value = "0.00", message = "La tarifa no puede ser negativa")
        @DecimalMax(value = "9999.99", message = "La tarifa diaria excede el maximo permitido")
        @Digits(integer = 4, fraction = 2, message = "Tarifa con maximo 2 decimales")
        BigDecimal tarifaDia
) { }
