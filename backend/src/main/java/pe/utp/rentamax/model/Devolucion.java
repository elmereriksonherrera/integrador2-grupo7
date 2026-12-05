package pe.utp.rentamax.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Entidad de la tabla "devolucion" (1:1 con alquiler; UNIQUE en alquiler_id). */
@Entity
@Table(name = "devolucion")
public class Devolucion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alquiler_id", nullable = false, unique = true)
    private Alquiler alquiler;

    @Column(name = "fecha_real", nullable = false)
    private LocalDate fechaReal;

    /** BUENO, DANADO o PERDIDO (los datos v1 pueden traer "BUEN ESTADO"). */
    @Column(name = "estado_equipo", nullable = false, length = 30)
    private String estadoEquipo;

    @Column(name = "mora_calculada", nullable = false, precision = 8, scale = 2)
    private BigDecimal moraCalculada = BigDecimal.ZERO;

    @Column(length = 255)
    private String observaciones;

    public Devolucion() { }

    public Integer getId() { return id; }
    public Alquiler getAlquiler() { return alquiler; }
    public void setAlquiler(Alquiler alquiler) { this.alquiler = alquiler; }
    public LocalDate getFechaReal() { return fechaReal; }
    public void setFechaReal(LocalDate fechaReal) { this.fechaReal = fechaReal; }
    public String getEstadoEquipo() { return estadoEquipo; }
    public void setEstadoEquipo(String estadoEquipo) { this.estadoEquipo = estadoEquipo; }
    public BigDecimal getMoraCalculada() { return moraCalculada; }
    public void setMoraCalculada(BigDecimal moraCalculada) { this.moraCalculada = moraCalculada; }
    public String getObservaciones() { return observaciones; }
    public void setObservaciones(String observaciones) { this.observaciones = observaciones; }
}
