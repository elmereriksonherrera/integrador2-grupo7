package pe.utp.rentamax.model;

import jakarta.persistence.*;

/**
 * Entidad de la tabla "cliente".
 * Proteccion del documento (DNI) en tres columnas (v2):
 *   - documento_enmascarado: 45****12, lo unico que ve el rol OPERADOR.
 *   - documento_cifrado: DNI completo cifrado con AES-256-GCM (cifrado en reposo a nivel de columna).
 *   - documento_hash: HMAC-SHA256 del DNI ("indice ciego") para buscar al cliente sin descifrar.
 */
@Entity
@Table(name = "cliente")
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 150)
    private String nombre;

    @Column(name = "documento_enmascarado", nullable = false, length = 20)
    private String documentoEnmascarado;

    @Column(name = "documento_cifrado", length = 255)
    private String documentoCifrado;

    @Column(name = "documento_hash", unique = true, length = 64)
    private String documentoHash;

    @Column(length = 20)
    private String telefono;

    public Cliente() { }

    public Cliente(String nombre, String documentoEnmascarado, String documentoCifrado, String documentoHash) {
        this.nombre = nombre;
        this.documentoEnmascarado = documentoEnmascarado;
        this.documentoCifrado = documentoCifrado;
        this.documentoHash = documentoHash;
    }

    public Integer getId() { return id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getDocumentoEnmascarado() { return documentoEnmascarado; }
    public String getDocumentoCifrado() { return documentoCifrado; }
    public String getDocumentoHash() { return documentoHash; }
    public String getTelefono() { return telefono; }
}
