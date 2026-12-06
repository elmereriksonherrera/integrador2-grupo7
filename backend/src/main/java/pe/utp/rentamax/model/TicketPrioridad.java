package pe.utp.rentamax.model;

import jakarta.persistence.*;

/** Catalogo de prioridades P1..P4 con su SLA (matriz impacto x urgencia, Sesion 27). */
@Entity
@Table(name = "ticket_prioridad")
public class TicketPrioridad {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true, length = 2)
    private String codigo;

    @Column(nullable = false, length = 30)
    private String nombre;

    @Column(name = "sla_respuesta_min", nullable = false)
    private Integer slaRespuestaMin;

    @Column(name = "sla_resolucion_min", nullable = false)
    private Integer slaResolucionMin;

    @Column(name = "nivel_soporte", nullable = false, length = 2)
    private String nivelSoporte;

    public TicketPrioridad() { }

    public Integer getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public Integer getSlaRespuestaMin() { return slaRespuestaMin; }
    public Integer getSlaResolucionMin() { return slaResolucionMin; }
    public String getNivelSoporte() { return nivelSoporte; }
}
