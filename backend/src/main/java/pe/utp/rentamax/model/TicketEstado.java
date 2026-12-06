package pe.utp.rentamax.model;

import jakarta.persistence.*;

/** Catalogo de estados del ticket: ABIERTO, EN_PROGRESO, RESUELTO, CERRADO. */
@Entity
@Table(name = "ticket_estado")
public class TicketEstado {

    public static final String ABIERTO = "ABIERTO";
    public static final String EN_PROGRESO = "EN_PROGRESO";
    public static final String RESUELTO = "RESUELTO";
    public static final String CERRADO = "CERRADO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true, length = 20)
    private String codigo;

    @Column(nullable = false, length = 40)
    private String nombre;

    @Column(nullable = false)
    private Integer orden;

    public TicketEstado() { }

    public Integer getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public Integer getOrden() { return orden; }
}
