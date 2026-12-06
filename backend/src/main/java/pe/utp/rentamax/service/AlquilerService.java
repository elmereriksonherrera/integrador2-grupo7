package pe.utp.rentamax.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.utp.rentamax.dto.AlquilerRequest;
import pe.utp.rentamax.dto.AlquilerResponse;
import pe.utp.rentamax.dto.DevolucionRequest;
import pe.utp.rentamax.model.*;
import pe.utp.rentamax.observability.MetricasNegocio;
import pe.utp.rentamax.repository.*;
import pe.utp.rentamax.security.DocumentoCipher;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * CAPA SERVICIO de alquileres y devoluciones. Reglas que antes vivian en el navegador y ahora
 * las aplica el servidor (una sola fuente de verdad para todos los usuarios):
 *   - Solo se alquila un equipo DISPONIBLE y sin cruce de fechas con otro alquiler vigente.
 *   - Bloqueo pesimista de la fila del equipo (SELECT ... FOR UPDATE) contra la doble reserva concurrente.
 *   - Dias y total los calcula el servidor con la tarifa guardada en la BD.
 *   - Devolucion: mora = dias de atraso x tarifa; el equipo pasa a DISPONIBLE, MANTENIMIENTO o BAJA.
 */
@Service
public class AlquilerService {

    private static final List<String> VIGENTES = List.of("ACTIVO", "ATRASADO");

    private final AlquilerRepository alquilerRepository;
    private final EquipoRepository equipoRepository;
    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final DevolucionRepository devolucionRepository;
    private final DocumentoCipher cipher;
    private final MetricasNegocio metricas;
    private final Clock clock;

    public AlquilerService(AlquilerRepository alquilerRepository, EquipoRepository equipoRepository,
                           ClienteRepository clienteRepository, UsuarioRepository usuarioRepository,
                           DevolucionRepository devolucionRepository, DocumentoCipher cipher,
                           MetricasNegocio metricas, Clock clock) {
        this.alquilerRepository = alquilerRepository;
        this.equipoRepository = equipoRepository;
        this.clienteRepository = clienteRepository;
        this.usuarioRepository = usuarioRepository;
        this.devolucionRepository = devolucionRepository;
        this.cipher = cipher;
        this.metricas = metricas;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AlquilerResponse> listar(boolean verDocCompleto) {
        return alquilerRepository.findAllByOrderByIdDesc().stream()
                .map(a -> aRespuesta(a, verDocCompleto)).toList();
    }

    @Transactional(readOnly = true)
    public AlquilerResponse obtener(Integer id, boolean verDocCompleto) {
        return aRespuesta(alquilerRepository.findWithDetalleById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Alquiler no encontrado")),
                verDocCompleto);
    }

    @Transactional
    public AlquilerResponse crear(AlquilerRequest req, String correoUsuario, boolean verDocCompleto) {
        LocalDate hoy = LocalDate.now(clock);
        if (!req.fin().isAfter(req.inicio())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha de fin debe ser posterior al inicio");
        }
        if (req.inicio().isBefore(hoy)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha de inicio no puede ser anterior a hoy");
        }
        if (ChronoUnit.DAYS.between(req.inicio(), req.fin()) > 365) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El alquiler no puede superar 365 dias");
        }
        Equipo equipo = equipoRepository.findByIdParaActualizar(req.equipoId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "El equipo no existe"));
        if (!"DISPONIBLE".equals(equipo.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El equipo no esta disponible");
        }
        if (alquilerRepository.existeCruce(equipo.getId(), req.inicio(), req.fin(), VIGENTES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El equipo no esta disponible en las fechas seleccionadas");
        }
        Usuario usuario = usuarioRepository.findByCorreo(correoUsuario)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no valido"));

        String dni = req.clienteDni().trim();
        String hash = cipher.indiceCiego(dni);
        Cliente cliente = clienteRepository.findByDocumentoHash(hash).orElseGet(() ->
                clienteRepository.save(new Cliente(req.clienteNombre().trim(), DocumentoCipher.enmascarar(dni),
                        cipher.cifrar(dni), hash)));

        int dias = (int) Math.max(1, ChronoUnit.DAYS.between(req.inicio(), req.fin()));
        Alquiler a = new Alquiler();
        a.setCodigo("TMP-" + Long.toHexString(System.nanoTime()));
        a.setEquipo(equipo);
        a.setCliente(cliente);
        a.setUsuario(usuario);
        a.setFechaInicio(req.inicio());
        a.setFechaPactadaDevolucion(req.fin());
        a.setDias(dias);
        a.setTotal(equipo.getTarifaDia().multiply(BigDecimal.valueOf(dias)));
        a.setEstado("ACTIVO");
        a.setCreadoEn(LocalDateTime.now(clock));
        a = alquilerRepository.saveAndFlush(a);
        a.setCodigo(String.format("ALQ-%04d", a.getId()));

        equipo.setEstado("ALQUILADO");
        metricas.alquilerCreado();
        return aRespuesta(a, verDocCompleto);
    }

    @Transactional
    public AlquilerResponse devolver(Integer id, DevolucionRequest req, boolean verDocCompleto) {
        Alquiler a = alquilerRepository.findByIdParaActualizar(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Alquiler no encontrado"));
        if (!VIGENTES.contains(a.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este alquiler ya fue cerrado");
        }
        String obs = req.observaciones() == null ? "" : req.observaciones().trim();
        if (!"BUENO".equals(req.condicion()) && obs.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Las observaciones son obligatorias si el equipo esta danado o perdido");
        }
        LocalDate hoy = LocalDate.now(clock);
        Equipo equipo = equipoRepository.findByIdParaActualizar(a.getEquipo().getId()).orElseThrow();
        long atraso = Math.max(0, ChronoUnit.DAYS.between(a.getFechaPactadaDevolucion(), hoy));

        Devolucion d = new Devolucion();
        d.setAlquiler(a);
        d.setFechaReal(hoy);
        d.setEstadoEquipo(req.condicion());
        d.setMoraCalculada(equipo.getTarifaDia().multiply(BigDecimal.valueOf(atraso)));
        d.setObservaciones(obs.isEmpty() ? null : obs);
        devolucionRepository.save(d);
        a.setDevolucion(d);
        a.setEstado("DEVUELTO");

        switch (req.condicion()) {
            case "BUENO" -> { equipo.setEstado("DISPONIBLE"); equipo.setMantenimientoDesde(null); }
            case "DANADO" -> { equipo.setEstado("MANTENIMIENTO"); equipo.setMantenimientoDesde(hoy); }
            default -> { equipo.setEstado("BAJA"); equipo.setMantenimientoDesde(null); }
        }
        metricas.devolucion(req.condicion());
        return aRespuesta(a, verDocCompleto);
    }

    private AlquilerResponse aRespuesta(Alquiler a, boolean verDocCompleto) {
        Cliente c = a.getCliente();
        String dni = c.getDocumentoEnmascarado();
        if (verDocCompleto && c.getDocumentoCifrado() != null) {
            dni = cipher.descifrar(c.getDocumentoCifrado());
        }
        String estado = a.getEstado();
        if ("ACTIVO".equals(estado) && a.getFechaPactadaDevolucion().isBefore(LocalDate.now(clock))) {
            estado = "ATRASADO";
        }
        Devolucion d = a.getDevolucion();
        String condicion = null;
        if (d != null) {
            String ee = d.getEstadoEquipo().toUpperCase();
            condicion = ee.startsWith("BUEN") ? "BUENO" : ee.startsWith("DA") ? "DANADO" : "PERDIDO";
        }
        return new AlquilerResponse(a.getId(), a.getCodigo(), a.getEquipo().getId(), a.getEquipo().getCodigo(),
                a.getEquipo().getNombre(), c.getNombre(), dni, a.getFechaInicio(), a.getFechaPactadaDevolucion(),
                a.getDias(), a.getTotal(), estado, a.getCreadoEn(), a.getUsuario().getCorreo(),
                d == null ? null : d.getFechaReal(), condicion,
                d == null ? null : d.getObservaciones(), d == null ? null : d.getMoraCalculada());
    }
}
