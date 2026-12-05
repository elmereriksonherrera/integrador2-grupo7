package pe.utp.rentamax.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Cifrado en reposo del documento del cliente (DNI) a nivel de columna.
 *  - cifrar():  AES-256-GCM (confidencialidad + integridad). Formato guardado: Base64( IV(12) || cifrado+tag ).
 *               Cada cifrado usa un IV aleatorio: el mismo DNI produce textos distintos.
 *  - indiceCiego(): HMAC-SHA256 del DNI con una clave derivada. Permite buscar "¿ya existe este cliente?"
 *               sin descifrar nada (UNIQUE en documento_hash).
 *  - enmascarar(): 45678912 -> 45****12, lo unico que ve un OPERADOR.
 * La clave (32 bytes en Base64) llega SOLO por la variable de entorno DATA_ENCRYPTION_KEY (fail-fast).
 */
@Component
public class DocumentoCipher {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec claveAes;
    private final SecretKeySpec claveHmac;
    private final SecureRandom random = new SecureRandom();

    public DocumentoCipher(@Value("${app.crypto.key}") String claveBase64) {
        byte[] clave;
        try {
            clave = Base64.getDecoder().decode(claveBase64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("DATA_ENCRYPTION_KEY debe estar en Base64", e);
        }
        if (clave.length != 32) {
            throw new IllegalStateException("DATA_ENCRYPTION_KEY debe tener 32 bytes (AES-256). Genere una con: openssl rand -base64 32");
        }
        this.claveAes = new SecretKeySpec(clave, "AES");
        // Clave distinta para el HMAC (separacion de claves): HMAC(clave, "indice-ciego")
        this.claveHmac = new SecretKeySpec(hmac(new SecretKeySpec(clave, "HmacSHA256"), "indice-ciego"), "HmacSHA256");
    }

    public String cifrar(String textoPlano) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, claveAes, new GCMParameterSpec(TAG_BITS, iv));
            byte[] cifrado = c.doFinal(textoPlano.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(
                    ByteBuffer.allocate(iv.length + cifrado.length).put(iv).put(cifrado).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar el documento", e);
        }
    }

    public String descifrar(String guardado) {
        try {
            byte[] todo = Base64.getDecoder().decode(guardado);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, claveAes, new GCMParameterSpec(TAG_BITS, todo, 0, IV_BYTES));
            byte[] plano = c.doFinal(todo, IV_BYTES, todo.length - IV_BYTES);
            return new String(plano, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // Dato alterado o clave equivocada: GCM detecta la manipulacion (falla el tag).
            throw new IllegalStateException("No se pudo descifrar el documento", e);
        }
    }

    public String indiceCiego(String documento) {
        return HexFormat.of().formatHex(hmac(claveHmac, documento));
    }

    public static String enmascarar(String documento) {
        if (documento == null || documento.length() < 5) return "****";
        return documento.substring(0, 2) + "*".repeat(documento.length() - 4) + documento.substring(documento.length() - 2);
    }

    private static byte[] hmac(SecretKeySpec clave, String dato) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(clave);
            return mac.doFinal(dato.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC no disponible", e);
        }
    }
}
