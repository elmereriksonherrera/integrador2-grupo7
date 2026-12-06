package pe.utp.rentamax.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Lo que el front ve de un alquiler. clienteDni llega COMPLETO solo si el rol tiene VER_DOC_COMPLETO;
 * al OPERADOR le llega enmascarado desde el servidor (antes lo enmascaraba el navegador).
 * estado: ACTIVO, ATRASADO (calculado: activo y fecha pactada vencida) o DEVUELTO.
 */
public record AlquilerResponse(Integer id, String codigo, Integer equipoId, String equipoCodigo, String equipoNombre,
                               String clienteNombre, String clienteDni, LocalDate inicio, LocalDate fin,
                               Integer dias, BigDecimal total, String estado, LocalDateTime creadoEn,
                               String registradoPor, LocalDate devueltoEn, String condicion,
                               String observaciones, BigDecimal mora) { }
