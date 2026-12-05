package pe.utp.rentamax.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Bitacora de cada ticket: deja la traza deteccion -> ticket -> solucion (registro unico, ITIL). */
@Entity
@Table(name = "ticket_historial")
public class TicketHistorial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    @Column(nullable = false)
    private LocalDateTime fecha;

    @Column(nullable = false, length = 150)
    private String actor;

    @Column(nullable = false, length = 40)
    private String accion;

    @Column(length = 500)
    private String detalle;

    public TicketHistorial() { }

    public TicketHistorial(Ticket ticket, LocalDateTime fecha, String actor, String accion, String detalle) {
        this.ticket = ticket;
        this.fecha = fecha;
        this.actor = actor;
        this.accion = accion;
        this.detalle = detalle;
    }

    public Integer getId() { return id; }
    public Ticket getTicket() { return ticket; }
    public LocalDateTime getFecha() { return fecha; }
    public String getActor() { return actor; }
    public String getAccion() { return accion; }
    public String getDetalle() { return detalle; }
}
