package almacen.conexion;

import almacen.util.ConfiguracionEnv;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;

/**
 * Clase encargada de administrar la conexión hacia la Base de Datos Relacional
 * SQL
 * (SQLite local por defecto, MySQL configurable mediante {@code .env} o HSQLDB
 * embebido).
 * Implementa el patrón Singleton e inicializa la estructura relacional
 * soportando
 * cantidades fraccionarias en productos pesables y trazabilidad de cobros QR de
 * Mercado Pago.
 */
public class ConexionBD {

    private static Connection conexionUnica = null;
    private static String motorActivo = "SQLITE";
    private static String rutaCarpetaDatos = "datos_almacen";
    private static final int MAX_BACKUPS_DIARIOS = 30;

    private ConexionBD() {
    }

    /**
     * Permite configurar una carpeta de datos alternativa (por ejemplo para pruebas
     * aisladas).
     */
    public static synchronized void configurarCarpetaDatos(String nuevaCarpeta) {
        if (nuevaCarpeta != null && !nuevaCarpeta.trim().isEmpty()) {
            cerrarConexion();
            rutaCarpetaDatos = nuevaCarpeta.trim();
        }
    }

    /**
     * Obtiene la instancia activa de conexión SQL (SQLite, MySQL o HSQLDB).
     */
    public static synchronized Connection obtenerConexion() throws SQLException {
        if (conexionUnica != null && !conexionUnica.isClosed()) {
            return conexionUnica;
        }

        String motorEnv = ConfiguracionEnv.obtener("DB_ENGINE", "SQLITE").trim().toUpperCase();

        // 1. Si el usuario configuró explícitamente MYSQL en el archivo .env
        if ("MYSQL".equals(motorEnv)) {
            String urlMysql = ConfiguracionEnv.obtener("DB_URL",
                    "jdbc:mysql://localhost:3306/almacen_pos?useSSL=false&serverTimezone=America/Argentina/Buenos_Aires");
            String userMysql = ConfiguracionEnv.obtener("DB_USER", "root");
            String passMysql = ConfiguracionEnv.obtener("DB_PASSWORD", "");
            try {
                Class.forName("com.mysql.cj.jdbc.Driver");
                conexionUnica = DriverManager.getConnection(urlMysql, userMysql, passMysql);
                motorActivo = "MYSQL";
                return conexionUnica;
            } catch (ClassNotFoundException exMysql) {
                throw new SQLException("No se encontró el driver JDBC de MySQL en el classpath.", exMysql);
            }
        }

        // 2. Base de datos local en carpeta datos_almacen (SQLite por defecto, fallback
        // HSQLDB)
        File carpetaDatos = new File(rutaCarpetaDatos);
        if (!carpetaDatos.exists()) {
            carpetaDatos.mkdirs();
        }

        try {
            Class.forName("org.sqlite.JDBC");
            String urlSqlite = "jdbc:sqlite:" + rutaCarpetaDatos + "/almacen_local.db";
            conexionUnica = DriverManager.getConnection(urlSqlite);
            motorActivo = "SQLITE";
            try (Statement stPragma = conexionUnica.createStatement()) {
                stPragma.execute("PRAGMA foreign_keys = ON;");
                stPragma.execute("PRAGMA journal_mode = WAL;");
                stPragma.execute("PRAGMA synchronous = FULL;");
                stPragma.execute("PRAGMA busy_timeout = 5000;");
            }
        } catch (ClassNotFoundException exSqlite) {
            try {
                Class.forName("org.hsqldb.jdbcDriver");
                try {
                    String urlHsqldb = "jdbc:hsqldb:file:" + rutaCarpetaDatos + "/almacen_sql;shutdown=true";
                    conexionUnica = DriverManager.getConnection(urlHsqldb, "SA", "");
                    try (Statement stTest = conexionUnica.createStatement()) {
                        stTest.execute("CREATE TABLE TEST_SYNC (id INT)");
                        stTest.execute("DROP TABLE TEST_SYNC");
                    }
                    motorActivo = "HSQLDB";
                } catch (SQLException exSync) {
                    conexionUnica = DriverManager.getConnection("jdbc:hsqldb:mem:" + rutaCarpetaDatos, "SA", "");
                    motorActivo = "HSQLDB";
                }
            } catch (ClassNotFoundException exHsql) {
                throw new SQLException("No se encontró ningún driver JDBC (SQLite, MySQL o HSQLDB) en el classpath.");
            }
        }

        return conexionUnica;
    }

    /**
     * Inicializa la estructura relacional (DDL) de la base de datos y aplica
     * migraciones suaves
     * para soportar cantidades fraccionarias en productos pesables y referencias de
     * Mercado Pago.
     */
    public static synchronized void inicializarBaseDeDatos() {
        try {
            Connection conn = obtenerConexion();
            Statement stmt = conn.createStatement();

            if ("SQLITE".equals(motorActivo)) {
                stmt.execute("CREATE TABLE IF NOT EXISTS PRODUCTO ("
                        + "codigo_barras VARCHAR(50) NOT NULL PRIMARY KEY, "
                        + "nombre VARCHAR(120) NOT NULL, "
                        + "categoria VARCHAR(60) NOT NULL, "
                        + "precio_unitario DECIMAL(12,2) NOT NULL, "
                        + "stock_actual DECIMAL(12,4) NOT NULL, "
                        + "stock_minimo DECIMAL(12,4) DEFAULT 5.0000 NOT NULL, "
                        + "activo BOOLEAN DEFAULT 1 NOT NULL)");

                stmt.execute("CREATE TABLE IF NOT EXISTS CLIENTE_DEUDOR ("
                        + "id_cliente INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "nombre_completo VARCHAR(120) NOT NULL, "
                        + "documento_dni VARCHAR(30) DEFAULT '' NOT NULL, "
                        + "telefono VARCHAR(40) DEFAULT '' NOT NULL, "
                        + "direccion VARCHAR(150) DEFAULT '' NOT NULL, "
                        + "activo BOOLEAN DEFAULT 1 NOT NULL)");

                stmt.execute("CREATE TABLE IF NOT EXISTS VENTA ("
                        + "id_venta INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "fecha_hora TIMESTAMP NOT NULL, "
                        + "monto_total DECIMAL(12,2) NOT NULL, "
                        + "cantidad_items INTEGER NOT NULL, "
                        + "metodo_pago VARCHAR(40) DEFAULT 'EFECTIVO' NOT NULL, "
                        + "estado_pago VARCHAR(30) DEFAULT 'PAGADA' NOT NULL, "
                        + "id_cliente INTEGER NULL, "
                        + "saldo_pendiente DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                        + "referencia_mp VARCHAR(100) DEFAULT '' NOT NULL, "
                        + "FOREIGN KEY (id_cliente) REFERENCES CLIENTE_DEUDOR(id_cliente))");

                stmt.execute("CREATE TABLE IF NOT EXISTS DETALLE_VENTA ("
                        + "id_detalle INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "id_venta INTEGER NOT NULL, "
                        + "codigo_barras VARCHAR(50) NOT NULL, "
                        + "descripcion_item VARCHAR(160) DEFAULT '' NOT NULL, "
                        + "cantidad INTEGER NOT NULL, "
                        + "peso_kilos DECIMAL(12,4) DEFAULT 0.0000 NOT NULL, "
                        + "gramos_vendidos INTEGER DEFAULT 0 NOT NULL, "
                        + "precio_unitario_historico DECIMAL(12,2) NOT NULL, "
                        + "subtotal DECIMAL(12,2) NOT NULL, "
                        + "FOREIGN KEY (id_venta) REFERENCES VENTA(id_venta) ON DELETE CASCADE, "
                        + "FOREIGN KEY (codigo_barras) REFERENCES PRODUCTO(codigo_barras))");

                stmt.execute("CREATE TABLE IF NOT EXISTS PAGO_DEUDA ("
                        + "id_pago INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "id_cliente INTEGER NOT NULL, "
                        + "fecha_hora TIMESTAMP NOT NULL, "
                        + "monto_entregado DECIMAL(12,2) NOT NULL, "
                        + "metodo_pago VARCHAR(40) DEFAULT 'EFECTIVO' NOT NULL, "
                        + "saldo_anterior DECIMAL(12,2) NOT NULL, "
                        + "saldo_restante DECIMAL(12,2) NOT NULL, "
                        + "observacion VARCHAR(250) DEFAULT '' NOT NULL, "
                        + "FOREIGN KEY (id_cliente) REFERENCES CLIENTE_DEUDOR(id_cliente))");

                stmt.execute("CREATE TABLE IF NOT EXISTS IMPUTACION_PAGO_TICKET ("
                        + "id_imputacion INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "id_pago INTEGER NOT NULL, "
                        + "id_venta INTEGER NOT NULL, "
                        + "monto_aplicado DECIMAL(12,2) NOT NULL, "
                        + "FOREIGN KEY (id_pago) REFERENCES PAGO_DEUDA(id_pago) ON DELETE CASCADE, "
                        + "FOREIGN KEY (id_venta) REFERENCES VENTA(id_venta) ON DELETE CASCADE)");

                stmt.execute("CREATE TABLE IF NOT EXISTS MOVIMIENTO_STOCK ("
                        + "id_movimiento INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "codigo_barras VARCHAR(50) NOT NULL, "
                        + "fecha_hora TIMESTAMP NOT NULL, "
                        + "cantidad_agregada DECIMAL(12,4) NOT NULL, "
                        + "origen VARCHAR(30) NOT NULL, "
                        + "observacion VARCHAR(200), "
                        + "FOREIGN KEY (codigo_barras) REFERENCES PRODUCTO(codigo_barras))");
            } else if ("MYSQL".equals(motorActivo)) {
                stmt.execute("CREATE TABLE IF NOT EXISTS PRODUCTO ("
                        + "codigo_barras VARCHAR(50) NOT NULL PRIMARY KEY, "
                        + "nombre VARCHAR(120) NOT NULL, "
                        + "categoria VARCHAR(60) NOT NULL, "
                        + "precio_unitario DECIMAL(12,2) NOT NULL, "
                        + "stock_actual DECIMAL(12,4) NOT NULL, "
                        + "stock_minimo DECIMAL(12,4) DEFAULT 5.0000 NOT NULL, "
                        + "activo BOOLEAN DEFAULT TRUE NOT NULL)");

                stmt.execute("CREATE TABLE IF NOT EXISTS CLIENTE_DEUDOR ("
                        + "id_cliente INT AUTO_INCREMENT PRIMARY KEY, "
                        + "nombre_completo VARCHAR(120) NOT NULL, "
                        + "documento_dni VARCHAR(30) DEFAULT '' NOT NULL, "
                        + "telefono VARCHAR(40) DEFAULT '' NOT NULL, "
                        + "direccion VARCHAR(150) DEFAULT '' NOT NULL, "
                        + "activo BOOLEAN DEFAULT TRUE NOT NULL)");

                stmt.execute("CREATE TABLE IF NOT EXISTS VENTA ("
                        + "id_venta INT AUTO_INCREMENT PRIMARY KEY, "
                        + "fecha_hora TIMESTAMP NOT NULL, "
                        + "monto_total DECIMAL(12,2) NOT NULL, "
                        + "cantidad_items INT NOT NULL, "
                        + "metodo_pago VARCHAR(40) DEFAULT 'EFECTIVO' NOT NULL, "
                        + "estado_pago VARCHAR(30) DEFAULT 'PAGADA' NOT NULL, "
                        + "id_cliente INT NULL, "
                        + "saldo_pendiente DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                        + "referencia_mp VARCHAR(100) DEFAULT '' NOT NULL, "
                        + "FOREIGN KEY (id_cliente) REFERENCES CLIENTE_DEUDOR(id_cliente))");

                stmt.execute("CREATE TABLE IF NOT EXISTS DETALLE_VENTA ("
                        + "id_detalle INT AUTO_INCREMENT PRIMARY KEY, "
                        + "id_venta INT NOT NULL, "
                        + "codigo_barras VARCHAR(50) NOT NULL, "
                        + "descripcion_item VARCHAR(160) DEFAULT '' NOT NULL, "
                        + "cantidad INT NOT NULL, "
                        + "peso_kilos DECIMAL(12,4) DEFAULT 0.0000 NOT NULL, "
                        + "gramos_vendidos INT DEFAULT 0 NOT NULL, "
                        + "precio_unitario_historico DECIMAL(12,2) NOT NULL, "
                        + "subtotal DECIMAL(12,2) NOT NULL, "
                        + "FOREIGN KEY (id_venta) REFERENCES VENTA(id_venta) ON DELETE CASCADE, "
                        + "FOREIGN KEY (codigo_barras) REFERENCES PRODUCTO(codigo_barras))");

                stmt.execute("CREATE TABLE IF NOT EXISTS PAGO_DEUDA ("
                        + "id_pago INT AUTO_INCREMENT PRIMARY KEY, "
                        + "id_cliente INT NOT NULL, "
                        + "fecha_hora TIMESTAMP NOT NULL, "
                        + "monto_entregado DECIMAL(12,2) NOT NULL, "
                        + "metodo_pago VARCHAR(40) DEFAULT 'EFECTIVO' NOT NULL, "
                        + "saldo_anterior DECIMAL(12,2) NOT NULL, "
                        + "saldo_restante DECIMAL(12,2) NOT NULL, "
                        + "observacion VARCHAR(250) DEFAULT '' NOT NULL, "
                        + "FOREIGN KEY (id_cliente) REFERENCES CLIENTE_DEUDOR(id_cliente))");

                stmt.execute("CREATE TABLE IF NOT EXISTS IMPUTACION_PAGO_TICKET ("
                        + "id_imputacion INT AUTO_INCREMENT PRIMARY KEY, "
                        + "id_pago INT NOT NULL, "
                        + "id_venta INT NOT NULL, "
                        + "monto_aplicado DECIMAL(12,2) NOT NULL, "
                        + "FOREIGN KEY (id_pago) REFERENCES PAGO_DEUDA(id_pago) ON DELETE CASCADE, "
                        + "FOREIGN KEY (id_venta) REFERENCES VENTA(id_venta) ON DELETE CASCADE)");

                stmt.execute("CREATE TABLE IF NOT EXISTS MOVIMIENTO_STOCK ("
                        + "id_movimiento INT AUTO_INCREMENT PRIMARY KEY, "
                        + "codigo_barras VARCHAR(50) NOT NULL, "
                        + "fecha_hora TIMESTAMP NOT NULL, "
                        + "cantidad_agregada DECIMAL(12,4) NOT NULL, "
                        + "origen VARCHAR(30) NOT NULL, "
                        + "observacion VARCHAR(200), "
                        + "FOREIGN KEY (codigo_barras) REFERENCES PRODUCTO(codigo_barras))");
            } else {
                ejecutarDdlSeguro(stmt, "CREATE TABLE PRODUCTO ("
                        + "codigo_barras VARCHAR(50) NOT NULL PRIMARY KEY, "
                        + "nombre VARCHAR(120) NOT NULL, "
                        + "categoria VARCHAR(60) NOT NULL, "
                        + "precio_unitario DECIMAL(12,2) NOT NULL, "
                        + "stock_actual DECIMAL(12,4) NOT NULL, "
                        + "stock_minimo DECIMAL(12,4) DEFAULT 5.0000 NOT NULL, "
                        + "activo BOOLEAN DEFAULT TRUE NOT NULL)");

                ejecutarDdlSeguro(stmt, "CREATE TABLE CLIENTE_DEUDOR ("
                        + "id_cliente INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1) PRIMARY KEY, "
                        + "nombre_completo VARCHAR(120) NOT NULL, "
                        + "documento_dni VARCHAR(30) DEFAULT '' NOT NULL, "
                        + "telefono VARCHAR(40) DEFAULT '' NOT NULL, "
                        + "direccion VARCHAR(150) DEFAULT '' NOT NULL, "
                        + "activo BOOLEAN DEFAULT TRUE NOT NULL)");

                ejecutarDdlSeguro(stmt, "CREATE TABLE VENTA ("
                        + "id_venta INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1) PRIMARY KEY, "
                        + "fecha_hora TIMESTAMP NOT NULL, "
                        + "monto_total DECIMAL(12,2) NOT NULL, "
                        + "cantidad_items INTEGER NOT NULL, "
                        + "metodo_pago VARCHAR(40) DEFAULT 'EFECTIVO' NOT NULL, "
                        + "estado_pago VARCHAR(30) DEFAULT 'PAGADA' NOT NULL, "
                        + "id_cliente INTEGER NULL, "
                        + "saldo_pendiente DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                        + "referencia_mp VARCHAR(100) DEFAULT '' NOT NULL, "
                        + "CONSTRAINT fk_venta_cli FOREIGN KEY (id_cliente) REFERENCES CLIENTE_DEUDOR(id_cliente))");

                ejecutarDdlSeguro(stmt, "CREATE TABLE DETALLE_VENTA ("
                        + "id_detalle INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1) PRIMARY KEY, "
                        + "id_venta INTEGER NOT NULL, "
                        + "codigo_barras VARCHAR(50) NOT NULL, "
                        + "descripcion_item VARCHAR(160) DEFAULT '' NOT NULL, "
                        + "cantidad INTEGER NOT NULL, "
                        + "peso_kilos DECIMAL(12,4) DEFAULT 0.0000 NOT NULL, "
                        + "gramos_vendidos INTEGER DEFAULT 0 NOT NULL, "
                        + "precio_unitario_historico DECIMAL(12,2) NOT NULL, "
                        + "subtotal DECIMAL(12,2) NOT NULL, "
                        + "CONSTRAINT fk_det_venta FOREIGN KEY (id_venta) REFERENCES VENTA(id_venta) ON DELETE CASCADE, "
                        + "CONSTRAINT fk_det_prod FOREIGN KEY (codigo_barras) REFERENCES PRODUCTO(codigo_barras))");

                ejecutarDdlSeguro(stmt, "CREATE TABLE PAGO_DEUDA ("
                        + "id_pago INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1) PRIMARY KEY, "
                        + "id_cliente INTEGER NOT NULL, "
                        + "fecha_hora TIMESTAMP NOT NULL, "
                        + "monto_entregado DECIMAL(12,2) NOT NULL, "
                        + "metodo_pago VARCHAR(40) DEFAULT 'EFECTIVO' NOT NULL, "
                        + "saldo_anterior DECIMAL(12,2) NOT NULL, "
                        + "saldo_restante DECIMAL(12,2) NOT NULL, "
                        + "observacion VARCHAR(250) DEFAULT '' NOT NULL, "
                        + "CONSTRAINT fk_pago_cli FOREIGN KEY (id_cliente) REFERENCES CLIENTE_DEUDOR(id_cliente))");

                ejecutarDdlSeguro(stmt, "CREATE TABLE IMPUTACION_PAGO_TICKET ("
                        + "id_imputacion INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1) PRIMARY KEY, "
                        + "id_pago INTEGER NOT NULL, "
                        + "id_venta INTEGER NOT NULL, "
                        + "monto_aplicado DECIMAL(12,2) NOT NULL, "
                        + "CONSTRAINT fk_imp_pago FOREIGN KEY (id_pago) REFERENCES PAGO_DEUDA(id_pago) ON DELETE CASCADE, "
                        + "CONSTRAINT fk_imp_venta FOREIGN KEY (id_venta) REFERENCES VENTA(id_venta) ON DELETE CASCADE)");

                ejecutarDdlSeguro(stmt, "CREATE TABLE MOVIMIENTO_STOCK ("
                        + "id_movimiento INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1) PRIMARY KEY, "
                        + "codigo_barras VARCHAR(50) NOT NULL, "
                        + "fecha_hora TIMESTAMP NOT NULL, "
                        + "cantidad_agregada DECIMAL(12,4) NOT NULL, "
                        + "origen VARCHAR(30) NOT NULL, "
                        + "observacion VARCHAR(200), "
                        + "CONSTRAINT fk_mov_prod FOREIGN KEY (codigo_barras) REFERENCES PRODUCTO(codigo_barras))");
            }

            // Migraciones no destructivas sobre bases de datos existentes
            ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN estado_pago VARCHAR(30) DEFAULT 'PAGADA' NOT NULL");
            ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN id_cliente INTEGER NULL");
            ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN saldo_pendiente DECIMAL(12,2) DEFAULT 0.00 NOT NULL");
            ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN referencia_mp VARCHAR(100) DEFAULT '' NOT NULL");
            ejecutarDdlSeguro(stmt,
                    "ALTER TABLE DETALLE_VENTA ADD COLUMN descripcion_item VARCHAR(160) DEFAULT '' NOT NULL");
            ejecutarDdlSeguro(stmt,
                    "ALTER TABLE DETALLE_VENTA ADD COLUMN peso_kilos DECIMAL(12,4) DEFAULT 0.0000 NOT NULL");
            ejecutarDdlSeguro(stmt, "ALTER TABLE DETALLE_VENTA ADD COLUMN gramos_vendidos INTEGER DEFAULT 0 NOT NULL");

            if ("HSQLDB".equals(motorActivo)) {
                ejecutarDdlSeguro(stmt, "ALTER TABLE PRODUCTO ALTER COLUMN stock_actual DECIMAL(12,4)");
                ejecutarDdlSeguro(stmt, "ALTER TABLE PRODUCTO ALTER COLUMN stock_minimo DECIMAL(12,4)");
                ejecutarDdlSeguro(stmt, "ALTER TABLE MOVIMIENTO_STOCK ALTER COLUMN cantidad_agregada DECIMAL(12,4)");
            }

            stmt.close();

            // Generar respaldo diario consistente al iniciar la jornada
            realizarBackupAutomatico();
        } catch (SQLException e) {
            System.err.println("Error al inicializar la estructura de la base de datos SQL: " + e.getMessage());
        }
    }

    /**
     * Crea un respaldo atómico y consistente de la base SQLite usando
     * {@code VACUUM INTO}
     * dentro de {@code <rutaCarpetaDatos>/backups/almacen_backup_YYYY-MM-DD.db},
     * rotando automáticamente para conservar los últimos
     * {@link #MAX_BACKUPS_DIARIOS} días.
     */
    public static synchronized File realizarBackupAutomatico() {
        if (!"SQLITE".equals(motorActivo)) {
            return null;
        }
        File archivoPrincipal = new File(rutaCarpetaDatos, "almacen_local.db");
        if (!archivoPrincipal.exists()) {
            return null;
        }

        File carpetaBackups = new File(rutaCarpetaDatos, "backups");
        if (!carpetaBackups.exists() && !carpetaBackups.mkdirs()) {
            return null;
        }

        String nombreDia = "almacen_backup_" + LocalDate.now().toString() + ".db";
        File archivoDestino = new File(carpetaBackups, nombreDia);
        File archivoTemp = new File(carpetaBackups, nombreDia + ".tmp");

        try {
            if (archivoTemp.exists()) {
                Files.deleteIfExists(archivoTemp.toPath());
            }

            Connection conn = obtenerConexion();
            String rutaEscapada = archivoTemp.getAbsolutePath().replace("'", "''");
            try (Statement stBackup = conn.createStatement()) {
                stBackup.execute("VACUUM INTO '" + rutaEscapada + "'");
            }

            Files.move(
                    archivoTemp.toPath(),
                    archivoDestino.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);

            rotarBackupsAntiguos(carpetaBackups);
            return archivoDestino;
        } catch (Exception ex) {
            System.err.println("Aviso al generar backup automático de SQLite: " + ex.getMessage());
            try {
                Files.deleteIfExists(archivoTemp.toPath());
            } catch (Exception exIgnorado) {
                // Ignorar limpieza de archivo temporal fallido
            }
            return null;
        }
    }

    private static void rotarBackupsAntiguos(File carpetaBackups) {
        File[] archivos = carpetaBackups
                .listFiles((dir, name) -> name.startsWith("almacen_backup_") && name.endsWith(".db"));
        if (archivos == null || archivos.length <= MAX_BACKUPS_DIARIOS) {
            return;
        }
        Arrays.sort(archivos, Comparator.comparing(File::getName).reversed());
        for (int i = MAX_BACKUPS_DIARIOS; i < archivos.length; i++) {
            archivos[i].delete();
        }
    }

    private static void ejecutarDdlSeguro(Statement stmt, String sql) {
        try {
            stmt.execute(sql);
        } catch (SQLException exIgnorado) {
            // La tabla o columna ya existe en el esquema
        }
    }

    public static synchronized void cerrarConexion() {
        try {
            if (conexionUnica != null && !conexionUnica.isClosed()) {
                if ("SQLITE".equals(motorActivo)) {
                    realizarBackupAutomatico();
                    try (Statement stWal = conexionUnica.createStatement()) {
                        stWal.execute("PRAGMA wal_checkpoint(TRUNCATE);");
                    } catch (SQLException exWal) {
                        // Continuar cierre normal si el checkpoint no aplica
                    }
                } else if ("HSQLDB".equals(motorActivo)) {
                    Statement st = conexionUnica.createStatement();
                    st.execute("SHUTDOWN");
                    st.close();
                }
                conexionUnica.close();
            }
            conexionUnica = null;
        } catch (SQLException e) {
            System.err.println("Aviso al cerrar la base de datos: " + e.getMessage());
        }
    }
}
