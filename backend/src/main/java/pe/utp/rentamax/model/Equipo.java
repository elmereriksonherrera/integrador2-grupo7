package pe.utp.rentamax.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Entidad de la tabla "equipo". El estado se restringe en la BD con un CHECK
 * (DISPONIBLE, ALQUILADO, MANTENIMIENTO, BAJA) y tambien se valida en el DTO:
 * doble validacion (aplicacion + base de datos).
 */
@Entity
@Table(name = "equipo")
public class Equipo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true, length = 20)
    private String codigo;

    @Column(nullable = false, length = 100)
    private String nombre;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private Categoria categoria;

    @Column(nullable = false, length = 20)
    private String estado;

    @Column(name = "stock_disponible", nullable = false)
    private Integer stockDisponible;

    @Column(name = "stock_minimo", nullable = false)
    private Integer stockMinimo;

    /** Tarifa diaria en soles (v2). La calcula el servidor para el total del alquiler. */
    @Column(name = "tarifa_dia", nullable = false, precision = 8, scale = 2)
    private BigDecimal tarifaDia = BigDecimal.ZERO;

    @Column(name = "registrado_en", nullable = false)
    private LocalDate registradoEn;

    /** Fecha en que el equipo entro a mantenimiento (alerta a los 7 dias). */
    @Column(name = "mantenimiento_desde")
    private LocalDate mantenimientoDesde;

    public Equipo() { }

    public Integer getId() { return id; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public Categoria getCategoria() { return categoria; }
    public void setCategoria(Categoria categoria) { this.categoria = categoria; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public Integer getStockDisponible() { return stockDisponible; }
    public void setStockDisponible(Integer stockDisponible) { this.stockDisponible = stockDisponible; }
    public Integer getStockMinimo() { return stockMinimo; }
    public void setStockMinimo(Integer stockMinimo) { this.stockMinimo = stockMinimo; }
    public BigDecimal getTarifaDia() { return tarifaDia; }
    public void setTarifaDia(BigDecimal tarifaDia) { this.tarifaDia = tarifaDia; }
    public LocalDate getRegistradoEn() { return registradoEn; }
    public void setRegistradoEn(LocalDate registradoEn) { this.registradoEn = registradoEn; }
    public LocalDate getMantenimientoDesde() { return mantenimientoDesde; }
    public void setMantenimientoDesde(LocalDate mantenimientoDesde) { this.mantenimientoDesde = mantenimientoDesde; }
}
