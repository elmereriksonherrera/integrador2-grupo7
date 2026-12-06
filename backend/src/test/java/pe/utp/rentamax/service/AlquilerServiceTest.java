package pe.utp.rentamax.service;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import pe.utp.rentamax.dto.AlquilerRequest;
import pe.utp.rentamax.dto.AlquilerResponse;
import pe.utp.rentamax.dto.DevolucionRequest;
import pe.utp.rentamax.model.*;
import pe.utp.rentamax.observability.MetricasNegocio;
import pe.utp.rentamax.repository.*;
import pe.utp.rentamax.security.DocumentoCipher;

import java.math.BigDecimal;
import java.time.*;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Reglas de negocio de alquiler y devolucion con repositorios simulados (sin BD). Fecha fija: 10/12/2026. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AlquilerServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);

    @Mock private AlquilerRepository alquilerRepository;
    @Mock private EquipoRepository equipoRepository;
    @Mock private ClienteRepository clienteRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private DevolucionRepository devolucionRepository;
    @Mock private TicketRepository ticketRepository;

    private final DocumentoCipher cipher = new DocumentoCipher(Base64.getEncoder().encodeToString(new byte[32]));
    private AlquilerService service;
    private Equipo equipo;

    @BeforeEach
    void preparar() {
        Clock clock = Clock.fixed(HOY.atStartOfDay(ZoneId.of("America/Lima")).toInstant(), ZoneId.of("America/Lima"));
        MetricasNegocio metricas = new MetricasNegocio(new SimpleMeterRegistry(), ticketRepository);
        service = new AlquilerService(alquilerRepository, equipoRepository, clienteRepository, usuarioRepository,
                devolucionRepository, cipher, metricas, clock);

        equipo = new Equipo();
        ReflectionTestUtils.setField(equipo, "id", 1);
        equipo.setCodigo("EQ-001");
        equipo.setNombre("Mezcladora");
        equipo.setEstado("DISPONIBLE");
        equipo.setTarifaDia(new BigDecimal("80.00"));
        when(equipoRepository.findByIdParaActualizar(1)).thenReturn(Optional.of(equipo));
        Usuario u = new Usuario("Carlos", "carlos@rentamax.pe", "hash", new Rol(Roles.OPERADOR, false, false));
        when(usuarioRepository.findByCorreo("carlos@rentamax.pe")).thenReturn(Optional.of(u));
        when(clienteRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(alquilerRepository.saveAndFlush(any())).thenAnswer(i -> {
            Alquiler a = i.getArgument(0);
            ReflectionTestUtils.setField(a, "id", 25);
            return a;
        });
    }

    private AlquilerRequest pedido(LocalDate inicio, LocalDate fin) {
        return new AlquilerRequest(1, "Juan Perez", "45678912", inicio, fin);
    }

    @Test
    @DisplayName("Alquiler valido: el servidor calcula dias y total, genera ALQ-0025 y marca el equipo ALQUILADO")
    void crearValido() {
        AlquilerResponse r = service.crear(pedido(HOY, HOY.plusDays(7)), "carlos@rentamax.pe", false);
        assertEquals("ALQ-0025", r.codigo());
        assertEquals(7, r.dias());
        assertEquals(new BigDecimal("560.00"), r.total());
        assertEquals("ALQUILADO", equipo.getEstado());
        assertEquals("45****12", r.clienteDni(), "El operador recibe el DNI enmascarado desde el servidor");
    }

    @Test
    @DisplayName("Con permiso VER_DOC_COMPLETO el DNI se descifra en el servidor")
    void dniCompletoParaSupervisora() {
        AlquilerResponse r = service.crear(pedido(HOY, HOY.plusDays(2)), "carlos@rentamax.pe", true);
        assertEquals("45678912", r.clienteDni());
    }

    @Test
    @DisplayName("Equipo no disponible -> 409")
    void equipoNoDisponible() {
        equipo.setEstado("MANTENIMIENTO");
        var ex = assertThrows(ResponseStatusException.class,
                () -> service.crear(pedido(HOY, HOY.plusDays(3)), "carlos@rentamax.pe", false));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    @DisplayName("Cruce de fechas con otro alquiler vigente -> 409")
    void cruceDeFechas() {
        when(alquilerRepository.existeCruce(eq(1), any(), any(), any())).thenReturn(true);
        var ex = assertThrows(ResponseStatusException.class,
                () -> service.crear(pedido(HOY, HOY.plusDays(3)), "carlos@rentamax.pe", false));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    @DisplayName("Fin igual o anterior al inicio -> 400; inicio en el pasado -> 400")
    void fechasInvalidas() {
        assertThrows(ResponseStatusException.class,
                () -> service.crear(pedido(HOY, HOY), "carlos@rentamax.pe", false));
        assertThrows(ResponseStatusException.class,
                () -> service.crear(pedido(HOY.minusDays(1), HOY.plusDays(2)), "carlos@rentamax.pe", false));
    }

    private Alquiler alquilerVencido(int diasAtraso) {
        Alquiler a = new Alquiler();
        ReflectionTestUtils.setField(a, "id", 9);
        a.setCodigo("ALQ-0009");
        a.setEquipo(equipo);
        a.setCliente(new Cliente("Juan", "45****12", null, "x"));
        a.setUsuario(new Usuario("Carlos", "carlos@rentamax.pe", "h", new Rol(Roles.OPERADOR, false, false)));
        a.setFechaInicio(HOY.minusDays(10));
        a.setFechaPactadaDevolucion(HOY.minusDays(diasAtraso));
        a.setDias(10 - diasAtraso);
        a.setTotal(BigDecimal.TEN);
        a.setEstado("ACTIVO");
        equipo.setEstado("ALQUILADO");
        when(alquilerRepository.findByIdParaActualizar(9)).thenReturn(Optional.of(a));
        return a;
    }

    @Test
    @DisplayName("Devolucion con 3 dias de atraso: mora = 3 x 80 = 240 y el equipo vuelve a DISPONIBLE")
    void devolucionConMora() {
        alquilerVencido(3);
        AlquilerResponse r = service.devolver(9, new DevolucionRequest("BUENO", ""), false);
        assertEquals(new BigDecimal("240.00"), r.mora());
        assertEquals("DEVUELTO", r.estado());
        assertEquals("DISPONIBLE", equipo.getEstado());
    }

    @Test
    @DisplayName("Equipo danado sin observaciones -> 400; con observaciones pasa a MANTENIMIENTO")
    void devolucionDanado() {
        alquilerVencido(0);
        assertThrows(ResponseStatusException.class, () -> service.devolver(9, new DevolucionRequest("DANADO", " "), false));
        service.devolver(9, new DevolucionRequest("DANADO", "Motor con falla"), false);
        assertEquals("MANTENIMIENTO", equipo.getEstado());
        assertEquals(HOY, equipo.getMantenimientoDesde());
    }
}
