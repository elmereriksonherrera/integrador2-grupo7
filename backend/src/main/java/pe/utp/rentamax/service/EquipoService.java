package pe.utp.rentamax.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.utp.rentamax.dto.EquipoRequest;
import pe.utp.rentamax.dto.EquipoResponse;
import pe.utp.rentamax.model.Categoria;
import pe.utp.rentamax.model.Equipo;
import pe.utp.rentamax.repository.CategoriaRepository;
import pe.utp.rentamax.repository.EquipoRepository;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** CAPA SERVICIO: reglas de negocio del inventario de equipos (CRUD sobre la tabla "equipo"). */
@Service
public class EquipoService {

    private final EquipoRepository equipoRepository;
    private final CategoriaRepository categoriaRepository;
    private final Clock clock;

    public EquipoService(EquipoRepository equipoRepository, CategoriaRepository categoriaRepository, Clock clock) {
        this.equipoRepository = equipoRepository;
        this.categoriaRepository = categoriaRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<EquipoResponse> listar(String estado) {
        List<Equipo> equipos = (estado == null || estado.isBlank())
                ? equipoRepository.findAllByOrderByCodigo()
                : equipoRepository.findByEstadoOrderByCodigo(estado);
        return equipos.stream().map(EquipoResponse::desde).toList();
    }

    @Transactional(readOnly = true)
    public EquipoResponse obtener(Integer id) {
        return EquipoResponse.desde(buscar(id));
    }

    @Transactional
    public EquipoResponse crear(EquipoRequest req) {
        boolean generarCodigo = req.codigo() == null || req.codigo().isBlank();
        if (!generarCodigo && equipoRepository.existsByCodigo(req.codigo().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe un equipo con el codigo " + req.codigo().trim());
        }
        Equipo e = new Equipo();
        aplicar(e, req);
        e.setRegistradoEn(LocalDate.now(clock));
        if (generarCodigo) {
            // Codigo temporal unico; luego se reemplaza por EQ-<id> dentro de la misma transaccion.
            e.setCodigo("TMP-" + Long.toHexString(System.nanoTime()));
            e = equipoRepository.saveAndFlush(e);
            e.setCodigo(String.format("EQ-%03d", e.getId()));
        }
        return EquipoResponse.desde(equipoRepository.save(e));
    }

    @Transactional
    public EquipoResponse actualizar(Integer id, EquipoRequest req) {
        Equipo e = buscar(id);
        if (req.codigo() != null && !req.codigo().isBlank()
                && equipoRepository.existsByCodigoAndIdNot(req.codigo().trim(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe otro equipo con ese codigo");
        }
        aplicar(e, req);
        return EquipoResponse.desde(equipoRepository.save(e));
    }

    @Transactional
    public void eliminar(Integer id) {
        equipoRepository.delete(buscar(id));
    }

    private Equipo buscar(Integer id) {
        return equipoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Equipo no encontrado"));
    }

    private void aplicar(Equipo e, EquipoRequest req) {
        Categoria cat = categoriaRepository.findById(req.categoriaId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "La categoria indicada no existe"));
        if (req.codigo() != null && !req.codigo().isBlank()) {
            e.setCodigo(req.codigo().trim());
        }
        e.setNombre(req.nombre().trim());
        e.setCategoria(cat);
        String estadoNuevo = req.estado() != null ? req.estado() : (e.getEstado() != null ? e.getEstado() : "DISPONIBLE");
        if ("MANTENIMIENTO".equals(estadoNuevo) && !"MANTENIMIENTO".equals(e.getEstado())) {
            e.setMantenimientoDesde(LocalDate.now(clock));
        } else if (!"MANTENIMIENTO".equals(estadoNuevo)) {
            e.setMantenimientoDesde(null);
        }
        e.setEstado(estadoNuevo);
        e.setStockDisponible(req.stockDisponible() != null ? req.stockDisponible()
                : (e.getStockDisponible() != null ? e.getStockDisponible() : 1));
        e.setStockMinimo(req.stockMinimo() != null ? req.stockMinimo()
                : (e.getStockMinimo() != null ? e.getStockMinimo() : 0));
        if (req.tarifaDia() != null) {
            e.setTarifaDia(req.tarifaDia());
        } else if (e.getTarifaDia() == null) {
            e.setTarifaDia(BigDecimal.ZERO);
        }
    }
}
