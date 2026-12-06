package pe.utp.rentamax.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Ticket con su SLA calculado. slaRespuestaCumplido / slaResolucionCumplido son null mientras el plazo
 * siga corriendo y aun no haya respuesta/solucion; true/false cuando ya se puede juzgar.
 */
public record TicketResponse(Integer id, String codigo, String titulo, String descripcion, String modulo,
                             String impacto, String urgencia, String prioridad, String prioridadNombre,
                             String nivelSoporte, String estado, String estadoNombre, String origen,
                             String reportadoPor, String asignadoA, Integer asignadoAId, String solucion,
                             LocalDateTime creadoEn, LocalDateTime primeraRespuesta, LocalDateTime resueltoEn,
                             LocalDateTime cerradoEn, LocalDateTime venceRespuesta, LocalDateTime venceResolucion,
                             Boolean slaRespuestaCumplido, Boolean slaResolucionCumplido,
                             Long minutosResolucion, List<Evento> historial) {

    public record Evento(LocalDateTime fecha, String actor, String accion, String detalle) { }
}
