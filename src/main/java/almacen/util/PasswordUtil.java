package almacen.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Utilidad criptográfica para hashing seguro de contraseñas de usuarios
 * utilizando PBKDF2WithHmacSHA256 con salt aleatorio por usuario y verificación
 * en tiempo constante (sin dependencias externas).
 */
public final class PasswordUtil {

    private static final String ALGORITMO = "PBKDF2WithHmacSHA256";
    private static final int ITERACIONES = 65536;
    private static final int LONGITUD_CLAVE_BITS = 256;
    private static final int LONGITUD_SALT_BYTES = 16;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private PasswordUtil() {
    }

    public static String generarSaltBase64() {
        byte[] salt = new byte[LONGITUD_SALT_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    public static String hashearPassword(char[] password, String saltBase64) {
        if (password == null || password.length == 0 || saltBase64 == null || saltBase64.isEmpty()) {
            throw new IllegalArgumentException("La contraseña y el salt son obligatorios.");
        }
        byte[] salt = Base64.getDecoder().decode(saltBase64);
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERACIONES, LONGITUD_CLAVE_BITS);
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance(ALGORITMO);
            byte[] hash = skf.generateSecret(spec).getEncoded();
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException | InvalidKeySpecException ex) {
            throw new IllegalStateException("Error al derivar hash de contraseña con PBKDF2.", ex);
        } finally {
            spec.clearPassword();
        }
    }

    public static boolean verificarPassword(char[] passwordIngresada, String saltBase64, String hashEsperadoBase64) {
        if (passwordIngresada == null || passwordIngresada.length == 0
                || saltBase64 == null || saltBase64.isEmpty()
                || hashEsperadoBase64 == null || hashEsperadoBase64.isEmpty()) {
            return false;
        }
        try {
            String hashCalculado = hashearPassword(passwordIngresada, saltBase64);
            byte[] a = Base64.getDecoder().decode(hashCalculado);
            byte[] b = Base64.getDecoder().decode(hashEsperadoBase64);
            return MessageDigest.isEqual(a, b);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
