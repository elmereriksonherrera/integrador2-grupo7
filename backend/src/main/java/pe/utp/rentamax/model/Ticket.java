package pe.utp.rentamax.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Ticket de incidente (tabla "ticket"). Entidades del taller de la Sesion 27/28:
 * Ticket, Estado (ticket_estado), Prioridad (ticket_prioridad) y Asignado_A (FK a usuario).
 */
@Entity
@Table(name = "ticket")
public class Ticket {

    public static final String ORIGEN_USUARIO = "USUARIO";
    public static final String ORIGEN_MONITOREO = "MONITOREO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true, length = 20)
    private String codigo;

    @Column(nullable = false, length = 120)
    private String titulo;

    @Column(nullable = false, length = 1000)
    private String descripcion;

    @Column(nullable = false, length = 40)
    private String modulo;

    @Column(nullable = false, length = 10)
    private String impacto;

    @Column(nullable = false, length = 10)
    private String urgencia;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "prioridad_id", nullable = false)
    private TicketPrioridad prioridad;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "estado_id", nullable = false)
    private TicketEstado estado;

    @Column(nullable = false, length = 12)
    private String origen;

    @Column(name = "alerta_clave", length = 120)
    private String alertaClave;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reportado_por")
    private Usuario reportadoPor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asignado_a")
    private Usuario asignadoA;

    @Column(length = 1000)
    private String solucion;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @Column(name = "primera_respuesta")
    private LocalDateTime primeraRespuesta;

    @Column(name = "resuelto_en")
    private LocalDateTime resueltoEn;

    @Column(name = "cerrado_en")
    private LocalDateTime cerradoEn;

    @OneToMany(mappedBy = "ticket", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("fecha ASC, id ASC")
    private List<TicketHistorial> historial = new ArrayList<>();

    public Ticket() { }

    public void agregarHistorial(String actor, String accion, String detalle, LocalDateTime fecha) {
        TicketHistorial h = new TicketHistorial(this, fecha, actor, accion, detalle);
        historial.add(h);
    }

    public Integer getId() { return id; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public String getModulo() { return modulo; }
    public void setModulo(String modulo) { this.modulo = modulo; }
    public String getImpacto() { return impacto; }
    public void setImpacto(String impacto) { this.impacto = impacto; }
    public String getUrgencia() { return urgencia; }
    public void setUrgencia(String urgencia) { this.urgencia = urgencia; }
    public TicketPrioridad getPrioridad() { return prioridad; }
    public void setPrioridad(TicketPrioridad prioridad) { this.prioridad = prioridad; }
    public TicketEstado getEstado() { return estado; }
    public void setEstado(TicketEstado estado) { this.estado = estado; }
    public String getOrigen() { return origen; }
    public void setOrigen(String origen) { this.origen = origen; }
    public String getAlertaClave() { return alertaClave; }
    public void setAlertaClave(String alertaClave) { this.alertaClave = alertaClave; }
    public Usuario getReportadoPor() { return reportadoPor; }
    public void setReportadoPor(Usuario reportadoPor) { this.reportadoPor = reportadoPor; }
    public Usuario getAsignadoA() { return asignadoA; }
    public void setAsignadoA(Usuario asignadoA) { this.asignadoA = asignadoA; }
    public String getSolucion() { return solucion; }
    public void setSolucion(String solucion) { this.solucion = solucion; }
    public LocalDateTime getCreadoEn() { return creadoEn; }
    public void setCreadoEn(LocalDateTime creadoEn) { this.creadoEn = creadoEn; }
    public LocalDateTime getPrimeraRespuesta() { return primeraRespuesta; }
    public void setPrimeraRespuesta(LocalDateTime primeraRespuesta) { this.primeraRespuesta = primeraRespuesta; }
    public LocalDateTime getResueltoEn() { return resueltoEn; }
    public void setResueltoEn(LocalDateTime resueltoEn) { this.resueltoEn = resueltoEn; }
    public LocalDateTime getCerradoEn() { return cerradoEn; }
    public void setCerradoEn(LocalDateTime cerradoEn) { this.cerradoEn = cerradoEn; }
    public List<TicketHistorial> getHistorial() { return historial; }
}
