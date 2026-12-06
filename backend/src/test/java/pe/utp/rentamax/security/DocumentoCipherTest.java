package pe.utp.rentamax.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

/** Cifrado en reposo del DNI (AES-256-GCM) e indice ciego (HMAC-SHA256). */
class DocumentoCipherTest {

    private static final String CLAVE = Base64.getEncoder().encodeToString(new byte[32]);
    private final DocumentoCipher cipher = new DocumentoCipher(CLAVE);

    @Test
    @DisplayName("Cifrar y descifrar devuelve el DNI original y el texto guardado no contiene el DNI")
    void idaYVuelta() {
        String guardado = cipher.cifrar("45678912");
        assertFalse(guardado.contains("45678912"));
        assertEquals("45678912", cipher.descifrar(guardado));
    }

    @Test
    @DisplayName("El mismo DNI cifrado dos veces da textos distintos (IV aleatorio)")
    void ivAleatorio() {
        assertNotEquals(cipher.cifrar("45678912"), cipher.cifrar("45678912"));
    }

    @Test
    @DisplayName("Un cifrado alterado se rechaza (GCM verifica integridad)")
    void integridad() {
        byte[] b = Base64.getDecoder().decode(cipher.cifrar("45678912"));
        b[b.length - 1] ^= 1;
        String alterado = Base64.getEncoder().encodeToString(b);
        assertThrows(IllegalStateException.class, () -> cipher.descifrar(alterado));
    }

    @Test
    @DisplayName("Indice ciego: deterministico (sirve para buscar) y distinto por DNI")
    void indiceCiego() {
        assertEquals(cipher.indiceCiego("45678912"), cipher.indiceCiego("45678912"));
        assertNotEquals(cipher.indiceCiego("45678912"), cipher.indiceCiego("45678913"));
        assertEquals(64, cipher.indiceCiego("45678912").length());
    }

    @Test
    @DisplayName("Mascara para el OPERADOR: 45678912 -> 45****12")
    void mascara() {
        assertEquals("45****12", DocumentoCipher.enmascarar("45678912"));
    }

    @Test
    @DisplayName("Fail-fast: una clave que no es de 32 bytes impide arrancar")
    void claveInvalida() {
        String corta = Base64.getEncoder().encodeToString(new byte[16]);
        assertThrows(IllegalStateException.class, () -> new DocumentoCipher(corta));
    }
}
