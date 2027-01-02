package almacen.util;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gestor de configuración que lee de forma segura las variables de entorno y credenciales
 * desde el archivo local {@code .env} (sin hardcodear tokens sensibles en el código fuente).
 * También soporta variables definidas en el entorno del sistema operativo ({@code System.getenv}).
 */
public class ConfiguracionEnv {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConfiguracionEnv.class);
    private static final Map<String, String> VARIABLES_ARCHIVO = new HashMap<>();
    private static final Map<String, String> OVERRIDES_UI = new HashMap<>();
    private static boolean cargado = false;

    private ConfiguracionEnv() {
    }

    /**
     * Aplica overrides configurados en base de datos desde la interfaz gráfica
     * (por ejemplo credenciales de Mercado Pago o modo simulación), con prioridad
     * sobre el archivo {@code .env} cuando tienen valor definido.
     */
    public static synchronized void aplicarOverridesUi(Map<String, String> overrides) {
        OVERRIDES_UI.clear();
        if (overrides != null) {
            for (Map.Entry<String, String> entry : overrides.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    OVERRIDES_UI.put(entry.getKey().trim(), entry.getValue().trim());
                }
            }
        }
    }

    public static synchronized void limpiarOverridesUi() {
        OVERRIDES_UI.clear();
    }

    /**
     * Carga o recarga las propiedades desde el archivo {@code .env} ubicado en la raíz del proyecto.
     */
    public static synchronized void recargar() {
        VARIABLES_ARCHIVO.clear();
        cargado = true;

        String[] rutasPosibles = new String[] {
            ".env",
            "SistemaAlmacenJava/.env",
            "../.env"
        };

        File archivoEncontrado = null;
        for (String ruta : rutasPosibles) {
            File f = new File(ruta);
            if (f.exists() && f.isFile()) {
                archivoEncontrado = f;
                break;
            }
        }

        if (archivoEncontrado == null) {
            return;
        }

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(archivoEncontrado), StandardCharsets.UTF_8))) {
            String linea;
            while ((linea = reader.readLine()) != null) {
                String limpia = linea.trim();
                if (limpia.isEmpty() || limpia.startsWith("#")) {
                    continue;
                }
                int idxIgual = limpia.indexOf('=');
                if (idxIgual > 0) {
                    String clave = limpia.substring(0, idxIgual).trim();
                    String valor = limpia.substring(idxIgual + 1).trim();
                    if ((valor.startsWith("\"") && valor.endsWith("\""))
                            || (valor.startsWith("'") && valor.endsWith("'"))) {
                        valor = valor.substring(1, valor.length() - 1).trim();
                    }
                    VARIABLES_ARCHIVO.put(clave, valor);
                }
            }
        } catch (IOException ex) {
            LOGGER.warn("Aviso al leer archivo .env: {}", ex.getMessage());
        }
    }

    /**
     * Obtiene el valor de una variable buscando primero en el archivo {@code .env}
     * y luego en las variables de entorno del sistema operativo.
     */
    public static String obtener(String clave, String valorPorDefecto) {
        if (!cargado) {
            recargar();
        }
        String valor = OVERRIDES_UI.get(clave);
        if (valor != null && !valor.isEmpty()) {
            return valor;
        }
        valor = VARIABLES_ARCHIVO.get(clave);
        if (valor == null || valor.isEmpty()) {
            valor = System.getenv(clave);
        }
        if (valor == null || valor.isEmpty()) {
            return valorPorDefecto;
        }
        return valor;
    }

    public static String getAccessToken() {
        String token = obtener("ACCESS_TOKEN", "");
        if (token.isEmpty()) {
            token = obtener("MP_ACCESS_TOKEN", "");
        }
        return token;
    }

    public static String getUserId() {
        String userId = obtener("USER_ID", "");
        if (userId.isEmpty()) {
            userId = obtener("MP_USER_ID", "");
        }
        return userId;
    }

    public static String getExternalPosId() {
        String posId = obtener("EXTERNAL_POS_ID", "");
        if (posId.isEmpty()) {
            posId = obtener("MP_EXTERNAL_POS_ID", "");
        }
        return posId;
    }

    public static int getPollingIntervalMs() {
        try {
            int ms = Integer.parseInt(obtener("MP_POLLING_INTERVAL_MS", "3000"));
            return Math.max(1500, ms);
        } catch (NumberFormatException e) {
            return 3000;
        }
    }

    public static int getPollingTimeoutSeconds() {
        try {
            int seg = Integer.parseInt(obtener("MP_POLLING_TIMEOUT_SECONDS", "180"));
            return Math.max(15, seg);
        } catch (NumberFormatException e) {
            return 180;
        }
    }

    public static boolean isModoSimulacionActivo() {
        String val = obtener("MP_MODO_SIMULACION", "false");
        return "true".equalsIgnoreCase(val) || "1".equals(val);
    }

    public static String getNombreNegocio() {
        return obtener("NEGOCIO_NOMBRE", "Punto de Venta y Gestión de Stock");
    }

    public static String getContactoSoporte() {
        return obtener("SOPORTE_CONTACTO", "Sistema POS de Almacén v1.0");
    }

    /**
     * Verifica si las credenciales de Mercado Pago están configuradas con valores reales
     * (y no vacías ni con los placeholders de .env.example).
     */
    public static boolean tieneCredencialesRealesMP() {
        String token = getAccessToken();
        String userId = getUserId();
        String posId = getExternalPosId();

        if (token.isEmpty() || userId.isEmpty() || posId.isEmpty()) {
            return false;
        }
        if (token.contains("0000000000000000") || token.contains("TU_ACCESS_TOKEN")
                || "123456789".equals(userId)) {
            return false;
        }
        return true;
    }
}
