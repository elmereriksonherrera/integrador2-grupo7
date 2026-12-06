package pe.utp.rentamax.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import pe.utp.rentamax.model.TicketEstado;
import pe.utp.rentamax.repository.TicketRepository;

import java.util.List;

/**
 * Metricas de NEGOCIO publicadas en /actuator/prometheus (ademas de las tecnicas: latencia, RPS, errores,
 * CPU, memoria, pool HikariCP). Prometheus las recolecta y Grafana las dibuja en el panel RentaMax.
 *   rentamax_alquileres_creados_total, rentamax_devoluciones_total{condicion},
 *   rentamax_incidentes_creados_total{origen,prioridad}, rentamax_incidentes_abiertos
 */
@Component
public class MetricasNegocio {

    private final MeterRegistry registry;
    private final Counter alquileres;

    public MetricasNegocio(MeterRegistry registry, TicketRepository ticketRepository) {
        this.registry = registry;
        this.alquileres = Counter.builder("rentamax.alquileres.creados")
                .description("Alquileres registrados").register(registry);
        Gauge.builder("rentamax.incidentes.abiertos", ticketRepository,
                        r -> r.contarPorEstados(List.of(TicketEstado.ABIERTO, TicketEstado.EN_PROGRESO)))
                .description("Tickets de incidente abiertos o en progreso").register(registry);
    }

    public void alquilerCreado() {
        alquileres.increment();
    }

    public void devolucion(String condicion) {
        Counter.builder("rentamax.devoluciones").tag("condicion", condicion)
                .description("Devoluciones registradas").register(registry).increment();
    }

    public void incidenteCreado(String origen, String prioridad) {
        Counter.builder("rentamax.incidentes.creados").tag("origen", origen).tag("prioridad", prioridad)
                .description("Tickets de incidente creados").register(registry).increment();
    }
}
