package pe.utp.rentamax.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.utp.rentamax.dto.AlertmanagerPayload;
import pe.utp.rentamax.dto.TicketRequest;
import pe.utp.rentamax.dto.TicketResponse;
import pe.utp.rentamax.dto.TicketUpdateRequest;
import pe.utp.rentamax.dto.UsuarioResponse;
import pe.utp.rentamax.model.*;
import pe.utp.rentamax.observability.MetricasNegocio;
import pe.utp.rentamax.repository.TicketEstadoRepository;
import pe.utp.rentamax.repository.TicketPrioridadRepository;
import pe.utp.rentamax.repository.TicketRepository;
import pe.utp.rentamax.repository.UsuarioRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gestion de Incidentes (Unidad 4, ISO/IEC 20000-1 cl. 8.6). Ciclo:
 *   Deteccion y registro (formulario del usuario o alerta automatica del monitoreo)
 *   -> Clasificacion y priorizacion (matriz impacto x urgencia -> P1..P4, calculada en el SERVIDOR)
 *   -> Diagnostico y resolucion (asignacion, EN_PROGRESO, RESUELTO con solucion obligatoria)
 *   -> Cierre (el solicitante confirma conformidad o reabre).
 * Cada paso queda en ticket_historial (registro unico) y el SLA se mide contra el catalogo de prioridades.
 */
@Service
public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);
    private static final Set<String> ABIERTOS = Set.of(TicketEstado.ABIERTO, TicketEstado.EN_PROGRESO);
    private static final String ACTOR_MONITOREO = "monitoreo (Alertmanager)";

    /** Matriz de priorizacion: clave "IMPACTO/URGENCIA" -> prioridad. */
    private static final Map<String, String> MATRIZ = Map.of(
            "ALTO/ALTA", "P1", "ALTO/MEDIA", "P2", "MEDIO/ALTA", "P2",
            "ALTO/BAJA", "P3", "MEDIO/MEDIA", "P3", "BAJO/ALTA", "P3",
            "MEDIO/BAJA", "P4", "BAJO/MEDIA", "P4", "BAJO/BAJA", "P4");

    private final TicketRepository ticketRepository;
    private final TicketPrioridadRepository prioridadRepository;
    private final TicketEstadoRepository estadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final MetricasNegocio metricas;
    private final Clock clock;

    public TicketService(TicketRepository ticketRepository, TicketPrioridadRepository prioridadRepository,
                         TicketEstadoRepository estadoRepository, UsuarioRepository usuarioRepository,
                         MetricasNegocio metricas, Clock clock) {
        this.ticketRepository = ticketRepository;
        this.prioridadRepository = prioridadRepository;
        this.estadoRepository = estadoRepository;
        this.usuarioRepository = usuarioRepository;
        this.metricas = metricas;
        this.clock = clock;
    }

    public static String prioridadPara(String impacto, String urgencia) {
        String p = MATRIZ.get(impacto + "/" + urgencia);
        if (p == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Impacto o urgencia invalidos");
        return p;
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> listar(String correo, boolean gestor) {
        List<Ticket> tickets = gestor ? ticketRepository.findAllByOrderByIdDesc()
                : ticketRepository.findByReportadoPorCorreoOrderByIdDesc(correo);
        return tickets.stream().map(t -> aRespuesta(t, false)).toList();
    }

    @Transactional(readOnly = true)
    public TicketResponse obtener(Integer id, String correo, boolean gestor) {
        Ticket t = buscar(id);
        verificarVisibilidad(t, correo, gestor);
        return aRespuesta(t, true);
    }

    @Transactional
    public TicketResponse crear(TicketRequest req, String correo) {
        Usuario reporta = usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no valido"));
        String prioridad = prioridadPara(req.impacto(), req.urgencia());
        Ticket t = nuevo(req.titulo().trim(), req.descripcion().trim(), req.modulo(), req.impacto(), req.urgencia(),
                prioridad, Ticket.ORIGEN_USUARIO);
        t.setReportadoPor(reporta);
        t.agregarHistorial(correo, "CREADO", "Reportado desde la mesa de ayuda (" + prioridad + ")", t.getCreadoEn());
        t = guardarConCodigo(t);
        metricas.incidenteCreado(Ticket.ORIGEN_USUARIO, prioridad);
        log.info("Incidente {} creado por {} con prioridad {}", t.getCodigo(), correo, prioridad);
        return aRespuesta(t, true);
    }

    @Transactional
    public TicketResponse actualizar(Integer id, TicketUpdateRequest req, String correo, boolean gestor) {
        Ticket t = buscar(id);
        verificarVisibilidad(t, correo, gestor);
        LocalDateTime ahora = LocalDateTime.now(clock);
        String actual = t.getEstado().getCodigo();

        if (!gestor) {
            // El solicitante solo puede confirmar la solucion (CERRADO) o reabrir (EN_PROGRESO) un ticket RESUELTO.
            boolean permitido = TicketEstado.RESUELTO.equals(actual)
                    && (TicketEstado.CERRADO.equals(req.estado()) || TicketEstado.EN_PROGRESO.equals(req.estado()))
                    && req.asignadoAId() == null && req.solucion() == null;
            if (!permitido) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Solo soporte (Supervisora o Administrador) gestiona el ticket; usted puede confirmar o reabrir cuando este RESUELTO");
            }
        }
        if (TicketEstado.CERRADO.equals(actual)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El ticket ya esta cerrado");
        }

        if (req.asignadoAId() != null) {
            Usuario asignado = usuarioRepository.findById(req.asignadoAId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Usuario asignado no existe"));
            if (Roles.OPERADOR.equals(asignado.getRol().getNombre())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solo se asigna a personal de soporte (Supervisora o Administrador)");
            }
            t.setAsignadoA(asignado);
            marcarRespuesta(t, ahora);
            t.agregarHistorial(correo, "ASIGNADO", "Asignado a " + asignado.getCorreo(), ahora);
        }
        if (req.solucion() != null && !req.solucion().isBlank()) {
            t.setSolucion(req.solucion().trim());
        }
        if (req.estado() != null && !req.estado().equals(actual)) {
            cambiarEstado(t, actual, req.estado(), correo, ahora);
        }
        if (req.comentario() != null && !req.comentario().isBlank()) {
            marcarRespuesta(t, ahora);
            t.agregarHistorial(correo, "COMENTARIO", req.comentario().trim(), ahora);
        }
        return aRespuesta(ticketRepository.save(t), true);
    }

    private void cambiarEstado(Ticket t, String actual, String nuevo, String actor, LocalDateTime ahora) {
        boolean valido = switch (actual) {
            case TicketEstado.ABIERTO -> Set.of(TicketEstado.EN_PROGRESO, TicketEstado.RESUELTO).contains(nuevo);
            case TicketEstado.EN_PROGRESO -> TicketEstado.RESUELTO.equals(nuevo);
            case TicketEstado.RESUELTO -> Set.of(TicketEstado.CERRADO, TicketEstado.EN_PROGRESO).contains(nuevo);
            default -> false;
        };
        if (!valido) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Transicion no permitida: " + actual + " -> " + nuevo);
        }
        if (TicketEstado.RESUELTO.equals(nuevo) && (t.getSolucion() == null || t.getSolucion().isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Para resolver el ticket registre la solucion aplicada");
        }
        t.setEstado(estado(nuevo));
        marcarRespuesta(t, ahora);
        switch (nuevo) {
            case TicketEstado.RESUELTO -> t.setResueltoEn(ahora);
            case TicketEstado.CERRADO -> t.setCerradoEn(ahora);
            case TicketEstado.EN_PROGRESO -> { if (TicketEstado.RESUELTO.equals(actual)) t.setResueltoEn(null); }
            default -> { }
        }
        String detalle = TicketEstado.RESUELTO.equals(nuevo) ? t.getSolucion()
                : TicketEstado.EN_PROGRESO.equals(nuevo) && TicketEstado.RESUELTO.equals(actual) ? "Reabierto por el solicitante"
                : null;
        t.agregarHistorial(actor, nuevo, detalle, ahora);
    }

    /**
     * Entrada automatica desde Alertmanager (Prometheus). Buenas practicas de la Sesion 30:
     *  - Deduplicacion: si ya hay un ticket abierto para la misma alerta, solo se agrega al historial.
     *  - critical -> P1 (impacto ALTO, urgencia ALTA); warning -> P2 (impacto MEDIO, urgencia ALTA).
     *  - Al resolverse la alerta se deja constancia y el ticket pasa a RESUELTO (recuperacion automatica);
     *    el cierre lo hace una persona despues de revisar.
     */
    @Transactional
    public int procesarAlertas(AlertmanagerPayload payload) {
        if (payload == null || payload.alerts() == null) return 0;
        int procesadas = 0;
        LocalDateTime ahora = LocalDateTime.now(clock);
        for (AlertmanagerPayload.Alerta a : payload.alerts()) {
            Map<String, String> labels = a.labels() == null ? Map.of() : a.labels();
            Map<String, String> notas = a.annotations() == null ? Map.of() : a.annotations();
            String nombre = recortar(labels.getOrDefault("alertname", "AlertaSinNombre"), 60);
            String instancia = recortar(labels.getOrDefault("instance", "servicio"), 55);
            String clave = nombre + "@" + instancia;
            String resumen = recortar(notas.getOrDefault("summary", nombre), 110);
            String descripcion = recortar(notas.getOrDefault("description", resumen)
                    + (notas.containsKey("runbook") ? " | Runbook: " + notas.get("runbook") : ""), 990);
            var abierto = ticketRepository.findFirstByAlertaClaveAndEstadoCodigoInOrderByIdDesc(clave, ABIERTOS);

            if ("resolved".equalsIgnoreCase(a.status())) {
                abierto.ifPresent(t -> {
                    if (t.getSolucion() == null) t.setSolucion("Recuperacion automatica detectada por el monitoreo; pendiente de revision y cierre.");
                    t.setEstado(estado(TicketEstado.RESUELTO));
                    t.setResueltoEn(ahora);
                    t.agregarHistorial(ACTOR_MONITOREO, "ALERTA_RESUELTA", "La alerta " + nombre + " volvio a la normalidad", ahora);
                    ticketRepository.save(t);
                });
            } else if (abierto.isPresent()) {
                Ticket t = abierto.get();
                t.agregarHistorial(ACTOR_MONITOREO, "ALERTA_REPETIDA", "La alerta sigue activa (deduplicada)", ahora);
                ticketRepository.save(t);
            } else {
                boolean critica = "critical".equalsIgnoreCase(labels.get("severity"));
                String impacto = critica ? "ALTO" : "MEDIO";
                String prioridad = prioridadPara(impacto, "ALTA");
                Ticket t = nuevo("[Alerta] " + resumen, descripcion, "Infraestructura", impacto, "ALTA",
                        prioridad, Ticket.ORIGEN_MONITOREO);
                t.setAlertaClave(clave);
                t.agregarHistorial(ACTOR_MONITOREO, "CREADO",
                        "Ticket automatico por alerta " + nombre + " (" + labels.getOrDefault("severity", "warning") + ")", ahora);
                t = guardarConCodigo(t);
                metricas.incidenteCreado(Ticket.ORIGEN_MONITOREO, prioridad);
                log.warn("Incidente {} creado automaticamente por la alerta {}", t.getCodigo(), clave);
            }
            procesadas++;
        }
        return procesadas;
    }

    @Transactional(readOnly = true)
    public List<UsuarioResponse> personalDeSoporte() {
        return usuarioRepository.findAll().stream()
                .filter(u -> !Roles.OPERADOR.equals(u.getRol().getNombre()))
                .map(UsuarioResponse::desde).toList();
    }

    // ----------------------------------------------------------------------------------

    private Ticket nuevo(String titulo, String descripcion, String modulo, String impacto, String urgencia,
                         String prioridad, String origen) {
        Ticket t = new Ticket();
        t.setTitulo(titulo);
        t.setDescripcion(descripcion);
        t.setModulo(modulo);
        t.setImpacto(impacto);
        t.setUrgencia(urgencia);
        t.setPrioridad(prioridadRepository.findByCodigo(prioridad)
                .orElseThrow(() -> new IllegalStateException("Falta la prioridad " + prioridad + " en ticket_prioridad")));
        t.setEstado(estado(TicketEstado.ABIERTO));
        t.setOrigen(origen);
        t.setCreadoEn(LocalDateTime.now(clock));
        return t;
    }

    private Ticket guardarConCodigo(Ticket t) {
        t.setCodigo("TMP-" + Long.toHexString(System.nanoTime()));
        t = ticketRepository.saveAndFlush(t);
        t.setCodigo(String.format("INC-%04d", t.getId()));
        return ticketRepository.save(t);
    }

    private TicketEstado estado(String codigo) {
        return estadoRepository.findByCodigo(codigo)
                .orElseThrow(() -> new IllegalStateException("Falta el estado " + codigo + " en ticket_estado"));
    }

    private Ticket buscar(Integer id) {
        return ticketRepository.findWithHistorialById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket no encontrado"));
    }

    private static void verificarVisibilidad(Ticket t, String correo, boolean gestor) {
        if (gestor) return;
        if (t.getReportadoPor() == null || !t.getReportadoPor().getCorreo().equals(correo)) {
            // 404 (no 403) para no revelar que el ticket existe
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket no encontrado");
        }
    }

    /**
     * true = se cumplio a tiempo; false = se incumplio (o ya vencio sin atencion);
     * null = aun no hay atencion y el plazo sigue corriendo.
     */
    static Boolean evaluarSla(LocalDateTime atendido, LocalDateTime vence, LocalDateTime ahora) {
        if (atendido != null) {
            return Boolean.valueOf(!atendido.isAfter(vence));
        }
        if (ahora.isAfter(vence)) {
            return Boolean.FALSE;
        }
        return null;
    }

    private static void marcarRespuesta(Ticket t, LocalDateTime ahora) {
        if (t.getPrimeraRespuesta() == null) t.setPrimeraRespuesta(ahora);
    }

    private static String recortar(String s, int max) {
        String limpio = s.replaceAll("[<>`]", "");
        return limpio.length() <= max ? limpio : limpio.substring(0, max);
    }

    private TicketResponse aRespuesta(Ticket t, boolean conHistorial) {
        TicketPrioridad p = t.getPrioridad();
        LocalDateTime venceResp = t.getCreadoEn().plusMinutes(p.getSlaRespuestaMin());
        LocalDateTime venceResol = t.getCreadoEn().plusMinutes(p.getSlaResolucionMin());
        LocalDateTime ahora = LocalDateTime.now(clock);
        Boolean slaResp = evaluarSla(t.getPrimeraRespuesta(), venceResp, ahora);
        Boolean slaResol = evaluarSla(t.getResueltoEn(), venceResol, ahora);
        Long minutos = t.getResueltoEn() == null ? null : Duration.between(t.getCreadoEn(), t.getResueltoEn()).toMinutes();
        List<TicketResponse.Evento> eventos = conHistorial
                ? t.getHistorial().stream().map(h -> new TicketResponse.Evento(h.getFecha(), h.getActor(), h.getAccion(), h.getDetalle())).toList()
                : List.of();
        return new TicketResponse(t.getId(), t.getCodigo(), t.getTitulo(), t.getDescripcion(), t.getModulo(),
                t.getImpacto(), t.getUrgencia(), p.getCodigo(), p.getNombre(), p.getNivelSoporte(),
                t.getEstado().getCodigo(), t.getEstado().getNombre(), t.getOrigen(),
                t.getReportadoPor() == null ? ACTOR_MONITOREO : t.getReportadoPor().getCorreo(),
                t.getAsignadoA() == null ? null : t.getAsignadoA().getCorreo(),
                t.getAsignadoA() == null ? null : t.getAsignadoA().getId(),
                t.getSolucion(), t.getCreadoEn(), t.getPrimeraRespuesta(), t.getResueltoEn(), t.getCerradoEn(),
                venceResp, venceResol, slaResp, slaResol, minutos, eventos);
    }
}
