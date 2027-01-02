package almacen.conexion;

import almacen.util.ConfiguracionEnv;
import almacen.util.PasswordUtil;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Clase encargada de administrar la conexión hacia la Base de Datos Relacional SQL
 * (SQLite local por defecto, MySQL configurable mediante {@code .env} o HSQLDB en disco).
 * Garantiza persistencia en disco (sin fallbacks volátiles en memoria), modo WAL,
 * migraciones no destructivas, índices de rendimiento y respaldos diarios atómicos.
 */
public class ConexionBD {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConexionBD.class);

    private static Connection conexionUnica = null;
    private static String motorActivo = "SQLITE";
    private static String rutaCarpetaDatos = resolverCarpetaDatosPorDefecto();
    private static String rutaBackupExterno = "";
    private static final int MAX_BACKUPS_DIARIOS = 30;

    private ConexionBD() {
    }

    /**
     * Resuelve el directorio persistente de datos:
     * 1) Si existe {@code DB_DIR} en {@code .env} o entorno del SO, usa esa ruta.
     * 2) Si ya existe {@code datos_almacen/almacen_local.db} en el directorio de trabajo (modo portable/dev), la conserva.
     * 3) En instalaciones de Windows (ej. Program Files vía jpackage), usa {@code %LOCALAPPDATA%\SistemaAlmacenPOS\datos_almacen}.
     */
    public static String resolverCarpetaDatosPorDefecto() {
        String dbDirEnv = ConfiguracionEnv.obtener("DB_DIR", "").trim();
        if (!dbDirEnv.isEmpty()) {
            return dbDirEnv;
        }
        File localDb = new File("datos_almacen", "almacen_local.db");
        File localDir = new File("datos_almacen");
        if (localDb.exists() || localDir.exists()) {
            return "datos_almacen";
        }
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.trim().isEmpty()) {
            return new File(new File(localAppData.trim(), "SistemaAlmacenPOS"), "datos_almacen").getAbsolutePath();
        }
        String userHome = System.getProperty("user.home", ".");
        return new File(new File(userHome, ".sistema_almacen_pos"), "datos_almacen").getAbsolutePath();
    }

    public static synchronized String getRutaCarpetaDatos() {
        return rutaCarpetaDatos;
    }

    /**
     * Permite configurar una carpeta de datos alternativa (por ejemplo para pruebas aisladas).
     */
    public static synchronized void configurarCarpetaDatos(String nuevaCarpeta) {
        if (nuevaCarpeta != null && !nuevaCarpeta.trim().isEmpty()) {
            cerrarConexion();
            rutaCarpetaDatos = nuevaCarpeta.trim();
        }
    }

    public static synchronized void configurarRutaBackupExterno(String nuevaRuta) {
        rutaBackupExterno = (nuevaRuta != null) ? nuevaRuta.trim() : "";
    }

    public static synchronized String getRutaBackupExterno() {
        return rutaBackupExterno;
    }

    public static synchronized String getMotorActivo() {
        return motorActivo;
    }

    /**
     * Obtiene la instancia activa de conexión SQL persistente (SQLite, MySQL o HSQLDB en archivo).
     */
    public static synchronized Connection obtenerConexion() throws SQLException {
        if (conexionUnica != null && !conexionUnica.isClosed()) {
            return conexionUnica;
        }

        String motorEnv = ConfiguracionEnv.obtener("DB_ENGINE", "SQLITE").trim().toUpperCase();

        // 1. Si el usuario configuró explícitamente MYSQL en el archivo .env
        if ("MYSQL".equals(motorEnv)) {
            String urlMysql = ConfiguracionEnv.obtener("DB_URL",
                    "jdbc:mysql://localhost:3306/almacen_pos?serverTimezone=America/Argentina/Buenos_Aires");
            String userMysql = ConfiguracionEnv.obtener("DB_USER", "root");
            String passMysql = ConfiguracionEnv.obtener("DB_PASSWORD", "");
            try {
                Class.forName("com.mysql.cj.jdbc.Driver");
                conexionUnica = DriverManager.getConnection(urlMysql, userMysql, passMysql);
                motorActivo = "MYSQL";
                LOGGER.info("Conexión MySQL establecida correctamente.");
                return conexionUnica;
            } catch (ClassNotFoundException exMysql) {
                throw new SQLException("No se encontró el driver JDBC compatible con MySQL en el classpath.", exMysql);
            }
        }

        // 2. Base de datos persistente local en carpeta datos_almacen (SQLite por defecto)
        File carpetaDatos = new File(rutaCarpetaDatos);
        if (!carpetaDatos.exists() && !carpetaDatos.mkdirs()) {
            throw new SQLException("No se pudo crear o acceder al directorio de datos: " + carpetaDatos.getAbsolutePath());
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
            LOGGER.info("Conexión SQLite WAL establecida en {}/almacen_local.db", rutaCarpetaDatos);
        } catch (ClassNotFoundException exSqlite) {
            try {
                Class.forName("org.hsqldb.jdbcDriver");
                String urlHsqldb = "jdbc:hsqldb:file:" + rutaCarpetaDatos + "/almacen_sql;shutdown=true";
                conexionUnica = DriverManager.getConnection(urlHsqldb, "SA", "");
                motorActivo = "HSQLDB";
                LOGGER.info("Conexión HSQLDB en disco establecida en {}/almacen_sql", rutaCarpetaDatos);
            } catch (ClassNotFoundException exHsql) {
                throw new SQLException("No se encontró ningún driver JDBC (SQLite o HSQLDB) en el classpath.", exHsql);
            } catch (SQLException exHsqlDisco) {
                // Prohibido hacer fallback silencioso a jdbc:hsqldb:mem: para nunca perder ventas reales
                throw new SQLException(
                        "No se pudo abrir la base de datos persistente en disco (" + rutaCarpetaDatos + "). "
                        + "Verifique que no haya otra instancia del sistema bloqueando los archivos.",
                        exHsqlDisco);
            }
        }

        return conexionUnica;
    }

    /**
     * Inicializa la estructura relacional (DDL), aplica migraciones suaves sobre bases existentes,
     * crea índices SQL de rendimiento y genera el respaldo diario inicial.
     */
    public static synchronized void inicializarBaseDeDatos() {
        try {
            Connection conn = obtenerConexion();
            try (Statement stmt = conn.createStatement()) {
                if ("SQLITE".equals(motorActivo)) {
                    stmt.execute("CREATE TABLE IF NOT EXISTS PRODUCTO ("
                            + "codigo_barras VARCHAR(50) NOT NULL PRIMARY KEY, "
                            + "nombre VARCHAR(120) NOT NULL, "
                            + "categoria VARCHAR(60) NOT NULL, "
                            + "precio_unitario DECIMAL(12,2) NOT NULL, "
                            + "precio_costo DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "porcentaje_ganancia_objetivo DECIMAL(8,2) NULL, "
                            + "stock_actual DECIMAL(12,4) NOT NULL, "
                            + "stock_minimo DECIMAL(12,4) DEFAULT 5.0000 NOT NULL, "
                            + "es_pesable BOOLEAN DEFAULT 0 NOT NULL, "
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
                            + "costo_unitario_historico DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "costo_total DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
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

                    stmt.execute("CREATE TABLE IF NOT EXISTS CONFIGURACION_NEGOCIO ("
                            + "clave VARCHAR(80) NOT NULL PRIMARY KEY, "
                            + "valor VARCHAR(500) DEFAULT '' NOT NULL)");

                    stmt.execute("CREATE TABLE IF NOT EXISTS PROMOCION_CATEGORIA ("
                            + "id_promocion INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "categoria VARCHAR(80) NOT NULL, "
                            + "cantidad_minima INTEGER NOT NULL, "
                            + "porcentaje_descuento DECIMAL(5,2) NOT NULL, "
                            + "activa BOOLEAN DEFAULT 1 NOT NULL)");

                    stmt.execute("CREATE TABLE IF NOT EXISTS USUARIO ("
                            + "id_usuario INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "username VARCHAR(60) NOT NULL UNIQUE, "
                            + "nombre_completo VARCHAR(120) NOT NULL, "
                            + "rol VARCHAR(20) NOT NULL, "
                            + "password_hash VARCHAR(200) NOT NULL, "
                            + "password_salt VARCHAR(80) NOT NULL, "
                            + "activo BOOLEAN DEFAULT 1 NOT NULL, "
                            + "debe_cambiar_clave BOOLEAN DEFAULT 0 NOT NULL, "
                            + "creado_en TIMESTAMP NOT NULL)");

                    stmt.execute("CREATE TABLE IF NOT EXISTS CAJA_TURNO ("
                            + "id_turno INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "id_usuario_apertura INTEGER NULL, "
                            + "usuario_apertura VARCHAR(80) DEFAULT '' NOT NULL, "
                            + "fecha_apertura TIMESTAMP NOT NULL, "
                            + "monto_inicial_efectivo DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "estado VARCHAR(20) DEFAULT 'ABIERTA' NOT NULL, "
                            + "id_usuario_cierre INTEGER NULL, "
                            + "usuario_cierre VARCHAR(80) DEFAULT '' NOT NULL, "
                            + "fecha_cierre TIMESTAMP NULL, "
                            + "efectivo_esperado DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "efectivo_contado DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "diferencia DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "observacion_cierre VARCHAR(300) DEFAULT '' NOT NULL)");

                    stmt.execute("CREATE TABLE IF NOT EXISTS MOVIMIENTO_CAJA ("
                            + "id_movimiento INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "id_turno INTEGER NOT NULL, "
                            + "fecha_hora TIMESTAMP NOT NULL, "
                            + "tipo VARCHAR(20) NOT NULL, "
                            + "monto DECIMAL(12,2) NOT NULL, "
                            + "concepto VARCHAR(200) NOT NULL, "
                            + "usuario VARCHAR(80) DEFAULT '' NOT NULL, "
                            + "FOREIGN KEY (id_turno) REFERENCES CAJA_TURNO(id_turno) ON DELETE CASCADE)");

                    stmt.execute("CREATE TABLE IF NOT EXISTS PAGO_VENTA ("
                            + "id_pago_venta INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "id_venta INTEGER NOT NULL, "
                            + "metodo_pago VARCHAR(40) NOT NULL, "
                            + "monto DECIMAL(12,2) NOT NULL, "
                            + "referencia_mp VARCHAR(100) DEFAULT '' NOT NULL, "
                            + "FOREIGN KEY (id_venta) REFERENCES VENTA(id_venta) ON DELETE CASCADE)");
                } else if ("MYSQL".equals(motorActivo)) {
                    stmt.execute("CREATE TABLE IF NOT EXISTS PRODUCTO ("
                            + "codigo_barras VARCHAR(50) NOT NULL PRIMARY KEY, "
                            + "nombre VARCHAR(120) NOT NULL, "
                            + "categoria VARCHAR(60) NOT NULL, "
                            + "precio_unitario DECIMAL(12,2) NOT NULL, "
                            + "precio_costo DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "porcentaje_ganancia_objetivo DECIMAL(8,2) NULL, "
                            + "stock_actual DECIMAL(12,4) NOT NULL, "
                            + "stock_minimo DECIMAL(12,4) DEFAULT 5.0000 NOT NULL, "
                            + "es_pesable BOOLEAN DEFAULT FALSE NOT NULL, "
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
                            + "costo_unitario_historico DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "costo_total DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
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

                    stmt.execute("CREATE TABLE IF NOT EXISTS CONFIGURACION_NEGOCIO ("
                            + "clave VARCHAR(80) NOT NULL PRIMARY KEY, "
                            + "valor VARCHAR(500) DEFAULT '' NOT NULL)");

                    stmt.execute("CREATE TABLE IF NOT EXISTS PROMOCION_CATEGORIA ("
                            + "id_promocion INT AUTO_INCREMENT PRIMARY KEY, "
                            + "categoria VARCHAR(80) NOT NULL, "
                            + "cantidad_minima INT NOT NULL, "
                            + "porcentaje_descuento DECIMAL(5,2) NOT NULL, "
                            + "activa BOOLEAN DEFAULT TRUE NOT NULL)");

                    stmt.execute("CREATE TABLE IF NOT EXISTS USUARIO ("
                            + "id_usuario INT AUTO_INCREMENT PRIMARY KEY, "
                            + "username VARCHAR(60) NOT NULL UNIQUE, "
                            + "nombre_completo VARCHAR(120) NOT NULL, "
                            + "rol VARCHAR(20) NOT NULL, "
                            + "password_hash VARCHAR(200) NOT NULL, "
                            + "password_salt VARCHAR(80) NOT NULL, "
                            + "activo BOOLEAN DEFAULT TRUE NOT NULL, "
                            + "debe_cambiar_clave BOOLEAN DEFAULT FALSE NOT NULL, "
                            + "creado_en TIMESTAMP NOT NULL)");

                    stmt.execute("CREATE TABLE IF NOT EXISTS CAJA_TURNO ("
                            + "id_turno INT AUTO_INCREMENT PRIMARY KEY, "
                            + "id_usuario_apertura INT NULL, "
                            + "usuario_apertura VARCHAR(80) DEFAULT '' NOT NULL, "
                            + "fecha_apertura TIMESTAMP NOT NULL, "
                            + "monto_inicial_efectivo DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "estado VARCHAR(20) DEFAULT 'ABIERTA' NOT NULL, "
                            + "id_usuario_cierre INT NULL, "
                            + "usuario_cierre VARCHAR(80) DEFAULT '' NOT NULL, "
                            + "fecha_cierre TIMESTAMP NULL, "
                            + "efectivo_esperado DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "efectivo_contado DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "diferencia DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "observacion_cierre VARCHAR(300) DEFAULT '' NOT NULL)");

                    stmt.execute("CREATE TABLE IF NOT EXISTS MOVIMIENTO_CAJA ("
                            + "id_movimiento INT AUTO_INCREMENT PRIMARY KEY, "
                            + "id_turno INT NOT NULL, "
                            + "fecha_hora TIMESTAMP NOT NULL, "
                            + "tipo VARCHAR(20) NOT NULL, "
                            + "monto DECIMAL(12,2) NOT NULL, "
                            + "concepto VARCHAR(200) NOT NULL, "
                            + "usuario VARCHAR(80) DEFAULT '' NOT NULL, "
                            + "FOREIGN KEY (id_turno) REFERENCES CAJA_TURNO(id_turno) ON DELETE CASCADE)");

                    stmt.execute("CREATE TABLE IF NOT EXISTS PAGO_VENTA ("
                            + "id_pago_venta INT AUTO_INCREMENT PRIMARY KEY, "
                            + "id_venta INT NOT NULL, "
                            + "metodo_pago VARCHAR(40) NOT NULL, "
                            + "monto DECIMAL(12,2) NOT NULL, "
                            + "referencia_mp VARCHAR(100) DEFAULT '' NOT NULL, "
                            + "FOREIGN KEY (id_venta) REFERENCES VENTA(id_venta) ON DELETE CASCADE)");
                } else {
                    ejecutarDdlSeguro(stmt, "CREATE TABLE PRODUCTO ("
                            + "codigo_barras VARCHAR(50) NOT NULL PRIMARY KEY, "
                            + "nombre VARCHAR(120) NOT NULL, "
                            + "categoria VARCHAR(60) NOT NULL, "
                            + "precio_unitario DECIMAL(12,2) NOT NULL, "
                            + "precio_costo DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "porcentaje_ganancia_objetivo DECIMAL(8,2) NULL, "
                            + "stock_actual DECIMAL(12,4) NOT NULL, "
                            + "stock_minimo DECIMAL(12,4) DEFAULT 5.0000 NOT NULL, "
                            + "es_pesable BOOLEAN DEFAULT FALSE NOT NULL, "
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
                            + "costo_unitario_historico DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "costo_total DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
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

                    ejecutarDdlSeguro(stmt, "CREATE TABLE CONFIGURACION_NEGOCIO ("
                            + "clave VARCHAR(80) NOT NULL PRIMARY KEY, "
                            + "valor VARCHAR(500) DEFAULT '' NOT NULL)");

                    ejecutarDdlSeguro(stmt, "CREATE TABLE PROMOCION_CATEGORIA ("
                            + "id_promocion INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1) PRIMARY KEY, "
                            + "categoria VARCHAR(80) NOT NULL, "
                            + "cantidad_minima INTEGER NOT NULL, "
                            + "porcentaje_descuento DECIMAL(5,2) NOT NULL, "
                            + "activa BOOLEAN DEFAULT TRUE NOT NULL)");

                    ejecutarDdlSeguro(stmt, "CREATE TABLE USUARIO ("
                            + "id_usuario INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1) PRIMARY KEY, "
                            + "username VARCHAR(60) NOT NULL UNIQUE, "
                            + "nombre_completo VARCHAR(120) NOT NULL, "
                            + "rol VARCHAR(20) NOT NULL, "
                            + "password_hash VARCHAR(200) NOT NULL, "
                            + "password_salt VARCHAR(80) NOT NULL, "
                            + "activo BOOLEAN DEFAULT TRUE NOT NULL, "
                            + "debe_cambiar_clave BOOLEAN DEFAULT FALSE NOT NULL, "
                            + "creado_en TIMESTAMP NOT NULL)");

                    ejecutarDdlSeguro(stmt, "CREATE TABLE CAJA_TURNO ("
                            + "id_turno INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1) PRIMARY KEY, "
                            + "id_usuario_apertura INTEGER NULL, "
                            + "usuario_apertura VARCHAR(80) DEFAULT '' NOT NULL, "
                            + "fecha_apertura TIMESTAMP NOT NULL, "
                            + "monto_inicial_efectivo DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "estado VARCHAR(20) DEFAULT 'ABIERTA' NOT NULL, "
                            + "id_usuario_cierre INTEGER NULL, "
                            + "usuario_cierre VARCHAR(80) DEFAULT '' NOT NULL, "
                            + "fecha_cierre TIMESTAMP NULL, "
                            + "efectivo_esperado DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "efectivo_contado DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "diferencia DECIMAL(12,2) DEFAULT 0.00 NOT NULL, "
                            + "observacion_cierre VARCHAR(300) DEFAULT '' NOT NULL)");

                    ejecutarDdlSeguro(stmt, "CREATE TABLE MOVIMIENTO_CAJA ("
                            + "id_movimiento INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1) PRIMARY KEY, "
                            + "id_turno INTEGER NOT NULL, "
                            + "fecha_hora TIMESTAMP NOT NULL, "
                            + "tipo VARCHAR(20) NOT NULL, "
                            + "monto DECIMAL(12,2) NOT NULL, "
                            + "concepto VARCHAR(200) NOT NULL, "
                            + "usuario VARCHAR(80) DEFAULT '' NOT NULL, "
                            + "CONSTRAINT fk_mov_caja_turno FOREIGN KEY (id_turno) REFERENCES CAJA_TURNO(id_turno) ON DELETE CASCADE)");

                    ejecutarDdlSeguro(stmt, "CREATE TABLE PAGO_VENTA ("
                            + "id_pago_venta INTEGER GENERATED BY DEFAULT AS IDENTITY (START WITH 1) PRIMARY KEY, "
                            + "id_venta INTEGER NOT NULL, "
                            + "metodo_pago VARCHAR(40) NOT NULL, "
                            + "monto DECIMAL(12,2) NOT NULL, "
                            + "referencia_mp VARCHAR(100) DEFAULT '' NOT NULL, "
                            + "CONSTRAINT fk_pago_vta FOREIGN KEY (id_venta) REFERENCES VENTA(id_venta) ON DELETE CASCADE)");
                }

                // Migraciones no destructivas sobre bases de datos existentes
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN estado_pago VARCHAR(30) DEFAULT 'PAGADA' NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN id_cliente INTEGER NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN saldo_pendiente DECIMAL(12,2) DEFAULT 0.00 NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN referencia_mp VARCHAR(100) DEFAULT '' NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN monto_recibido DECIMAL(12,2) DEFAULT 0.00 NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN vuelto DECIMAL(12,2) DEFAULT 0.00 NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN id_usuario INTEGER NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN usuario_nombre VARCHAR(80) DEFAULT '' NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN id_turno INTEGER NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN motivo_anulacion VARCHAR(250) DEFAULT '' NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN fecha_anulacion TIMESTAMP NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE VENTA ADD COLUMN usuario_anulacion VARCHAR(80) DEFAULT '' NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE PAGO_DEUDA ADD COLUMN id_turno INTEGER NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE PAGO_DEUDA ADD COLUMN usuario_nombre VARCHAR(80) DEFAULT '' NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE DETALLE_VENTA ADD COLUMN descripcion_item VARCHAR(160) DEFAULT '' NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE DETALLE_VENTA ADD COLUMN peso_kilos DECIMAL(12,4) DEFAULT 0.0000 NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE DETALLE_VENTA ADD COLUMN gramos_vendidos INTEGER DEFAULT 0 NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE PRODUCTO ADD COLUMN precio_costo DECIMAL(12,2) DEFAULT 0.00 NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE PRODUCTO ADD COLUMN porcentaje_ganancia_objetivo DECIMAL(8,2) NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE DETALLE_VENTA ADD COLUMN costo_unitario_historico DECIMAL(12,2) DEFAULT 0.00 NOT NULL");
                ejecutarDdlSeguro(stmt, "ALTER TABLE DETALLE_VENTA ADD COLUMN costo_total DECIMAL(12,2) DEFAULT 0.00 NOT NULL");

                // Migración de columna explícita es_pesable preservando comportamiento en bases preexistentes
                boolean colPesableNueva = intentarEjecutarDdl(
                        stmt,
                        "SQLITE".equals(motorActivo)
                                ? "ALTER TABLE PRODUCTO ADD COLUMN es_pesable BOOLEAN DEFAULT 0 NOT NULL"
                                : "ALTER TABLE PRODUCTO ADD COLUMN es_pesable BOOLEAN DEFAULT FALSE NOT NULL");
                if (colPesableNueva) {
                    String literalTrue = "SQLITE".equals(motorActivo) ? "1" : "TRUE";
                    ejecutarDdlSeguro(stmt,
                            "UPDATE PRODUCTO SET es_pesable = " + literalTrue + " WHERE "
                                    + "LOWER(categoria) LIKE '%kilo%' OR LOWER(categoria) LIKE '%peso%' OR "
                                    + "LOWER(categoria) LIKE '%gramo%' OR LOWER(categoria) LIKE '%carne%' OR "
                                    + "LOWER(categoria) LIKE '%carnicer%' OR LOWER(categoria) LIKE '%fiambre%' OR "
                                    + "LOWER(categoria) LIKE '%fiambrer%' OR LOWER(categoria) LIKE '%verdura%' OR "
                                    + "LOWER(categoria) LIKE '%fruta%' OR LOWER(categoria) LIKE '%pan%' OR "
                                    + "LOWER(categoria) LIKE '%queso%' OR LOWER(categoria) LIKE '%granel%' OR "
                                    + "LOWER(categoria) LIKE '%snacks%'");
                    LOGGER.info("Migración automática de columna PRODUCTO.es_pesable completada.");
                }

                if ("HSQLDB".equals(motorActivo)) {
                    ejecutarDdlSeguro(stmt, "ALTER TABLE PRODUCTO ALTER COLUMN stock_actual DECIMAL(12,4)");
                    ejecutarDdlSeguro(stmt, "ALTER TABLE PRODUCTO ALTER COLUMN stock_minimo DECIMAL(12,4)");
                    ejecutarDdlSeguro(stmt, "ALTER TABLE MOVIMIENTO_STOCK ALTER COLUMN cantidad_agregada DECIMAL(12,4)");
                }

                // Índices de rendimiento para reportes por fecha, cuentas corrientes, caja y pagos mixtos
                ejecutarDdlSeguro(stmt, "CREATE INDEX IF NOT EXISTS idx_venta_fecha ON VENTA(fecha_hora)");
                ejecutarDdlSeguro(stmt, "CREATE INDEX IF NOT EXISTS idx_venta_cliente_estado ON VENTA(id_cliente, estado_pago)");
                ejecutarDdlSeguro(stmt, "CREATE INDEX IF NOT EXISTS idx_venta_turno_estado ON VENTA(id_turno, estado_pago)");
                ejecutarDdlSeguro(stmt, "CREATE INDEX IF NOT EXISTS idx_detalle_venta_id ON DETALLE_VENTA(id_venta)");
                ejecutarDdlSeguro(stmt, "CREATE INDEX IF NOT EXISTS idx_detalle_producto ON DETALLE_VENTA(codigo_barras)");
                ejecutarDdlSeguro(stmt, "CREATE INDEX IF NOT EXISTS idx_pago_deuda_cliente ON PAGO_DEUDA(id_cliente, fecha_hora)");
                ejecutarDdlSeguro(stmt, "CREATE INDEX IF NOT EXISTS idx_pago_deuda_turno ON PAGO_DEUDA(id_turno)");
                ejecutarDdlSeguro(stmt, "CREATE INDEX IF NOT EXISTS idx_mov_stock_prod ON MOVIMIENTO_STOCK(codigo_barras, fecha_hora)");
                ejecutarDdlSeguro(stmt, "CREATE INDEX IF NOT EXISTS idx_pago_venta_id ON PAGO_VENTA(id_venta)");
                ejecutarDdlSeguro(stmt, "CREATE INDEX IF NOT EXISTS idx_caja_turno_estado ON CAJA_TURNO(estado)");
                ejecutarDdlSeguro(stmt, "CREATE INDEX IF NOT EXISTS idx_mov_caja_turno ON MOVIMIENTO_CAJA(id_turno)");
            }

            sembrarUsuarioAdminInicial(conn);
            sembrarPromocionesIniciales(conn);
            cargarRutaBackupExternoDesdeBD(conn);

            // Generar respaldo diario consistente al iniciar la jornada
            realizarBackupAutomatico();
        } catch (SQLException e) {
            LOGGER.error("Fallo crítico al inicializar la estructura de la base de datos SQL", e);
            throw new IllegalStateException("No se pudo inicializar la base de datos persistente: " + e.getMessage(), e);
        }
    }

    /**
     * Crea un respaldo atómico y consistente de la base SQLite usando {@code VACUUM INTO}
     * dentro de {@code <rutaCarpetaDatos>/backups/almacen_backup_YYYY-MM-DD.db},
     * rotando automáticamente para conservar los últimos {@link #MAX_BACKUPS_DIARIOS} días.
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
            replicarBackupEnCarpetaExterna(archivoDestino, nombreDia);
            return archivoDestino;
        } catch (Exception ex) {
            LOGGER.warn("Aviso al generar backup automático de SQLite: {}", ex.getMessage());
            try {
                Files.deleteIfExists(archivoTemp.toPath());
            } catch (Exception exIgnorado) {
                // Ignorar limpieza de archivo temporal fallido
            }
            return null;
        }
    }

    private static final DateTimeFormatter FMT_PRE_RESTORE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss");

    /**
     * Valida estrictamente que un archivo candidato sea un backup SQLite íntegro
     * y estructuralmente compatible con el esquema de Sistema POS de Almacén:
     * 1) Firma mágica de SQLite 3 (16 bytes).
     * 2) {@code PRAGMA integrity_check} == {@code ok}.
     * 3) Presencia de todas las tablas núcleo y sus columnas obligatorias.
     *
     * @return {@code "OK"} si es compatible, o {@code "ERROR: ..."} describiendo el motivo del rechazo.
     */
    public static synchronized String validarArchivoBackupCompatible(File archivoBackup) {
        if (!"SQLITE".equals(motorActivo)) {
            return "ERROR: La restauración de archivos .db solo está disponible cuando el motor activo es SQLITE.";
        }
        if (archivoBackup == null || !archivoBackup.exists() || !archivoBackup.isFile()) {
            return "ERROR: El archivo de backup seleccionado no existe.";
        }
        long tamanio = archivoBackup.length();
        if (tamanio < 100L) {
            return "ERROR: El archivo seleccionado está vacío o no es una base de datos SQLite válida.";
        }
        if (tamanio > 512L * 1024L * 1024L) {
            return "ERROR: El archivo excede el tamaño máximo permitido para restauración (512 MB).";
        }

        File archivoActual = new File(rutaCarpetaDatos, "almacen_local.db");
        try {
            if (archivoActual.exists()
                    && archivoBackup.getCanonicalFile().equals(archivoActual.getCanonicalFile())) {
                return "ERROR: El archivo seleccionado es la base de datos actualmente en uso.";
            }
        } catch (Exception exIgnorado) {
            // Continuar validación
        }

        // 1. Verificar firma mágica "SQLite format 3\0" en los primeros 16 bytes
        byte[] header = new byte[16];
        try (FileInputStream fis = new FileInputStream(archivoBackup)) {
            int leidos = fis.read(header);
            String firma = new String(header, 0, Math.max(0, leidos), StandardCharsets.US_ASCII);
            if (leidos < 16 || !"SQLite format 3\0".equals(firma)) {
                return "ERROR: El archivo no tiene formato SQLite válido (solo se admiten backups .db del sistema).";
            }
        } catch (Exception ex) {
            return "ERROR: No se pudo leer el archivo seleccionado: " + ex.getMessage();
        }

        // 2. Abrir conexión temporal en modo solo lectura y verificar integridad + estructura de tablas/columnas
        Properties props = new Properties();
        props.setProperty("open_mode", "1"); // SQLITE_OPEN_READONLY
        String urlTemporal = "jdbc:sqlite:" + archivoBackup.getAbsolutePath();
        try {
            Class.forName("org.sqlite.JDBC");
            try (Connection connTemp = DriverManager.getConnection(urlTemporal, props);
                 Statement st = connTemp.createStatement()) {

                // Integridad física del archivo SQLite
                try (ResultSet rsInt = st.executeQuery("PRAGMA integrity_check;")) {
                    if (!rsInt.next() || !"ok".equalsIgnoreCase(rsInt.getString(1))) {
                        return "ERROR: El archivo de backup está dañado (falló PRAGMA integrity_check).";
                    }
                }

                // Tablas presentes en el backup
                Set<String> tablasEncontradas = new HashSet<>();
                try (ResultSet rsTab = st.executeQuery(
                        "SELECT UPPER(name) FROM sqlite_master WHERE type = 'table'")) {
                    while (rsTab.next()) {
                        tablasEncontradas.add(rsTab.getString(1));
                    }
                }

                Map<String, List<String>> esquemaObligatorio = construirEsquemaMinimoObligatorio();
                for (Map.Entry<String, List<String>> req : esquemaObligatorio.entrySet()) {
                    String tablaReq = req.getKey();
                    if (!tablasEncontradas.contains(tablaReq)) {
                        return "ERROR: El backup no es compatible con este sistema (falta la tabla obligatoria '"
                                + tablaReq + "').";
                    }
                    Set<String> columnasTabla = new HashSet<>();
                    try (ResultSet rsCols = st.executeQuery("PRAGMA table_info(" + tablaReq + ");")) {
                        while (rsCols.next()) {
                            String col = rsCols.getString("name");
                            if (col != null) {
                                columnasTabla.add(col.trim().toLowerCase());
                            }
                        }
                    }
                    for (String colReq : req.getValue()) {
                        if (!columnasTabla.contains(colReq)) {
                            return "ERROR: El backup no es compatible con este sistema (falta la columna '"
                                    + tablaReq + "." + colReq + "').";
                        }
                    }
                }
            }
            return "OK";
        } catch (Exception ex) {
            return "ERROR: El archivo no pudo validarse como backup SQLite compatible: " + ex.getMessage();
        }
    }

    /**
     * Restaura un backup SQLite previamente validado:
     * 1) Valida firma, integridad y esquema compatible.
     * 2) Genera un respaldo de seguridad automático de la BD actual antes de reemplazarla.
     * 3) Cierra la conexión, limpia los archivos {@code -wal}/{@code -shm}, sustituye atómicamente
     *    {@code almacen_local.db} y re-ejecuta {@link #inicializarBaseDeDatos()} para aplicar migraciones.
     * 4) Si ocurre cualquier fallo, revierte automáticamente al respaldo preventivo.
     */
    public static synchronized String restaurarBackupDesdeArchivo(File archivoBackup) {
        String validacion = validarArchivoBackupCompatible(archivoBackup);
        if (!"OK".equals(validacion)) {
            return validacion;
        }

        File carpetaDatos = new File(rutaCarpetaDatos);
        File archivoDestino = new File(carpetaDatos, "almacen_local.db");
        File carpetaBackups = new File(carpetaDatos, "backups");
        if (!carpetaBackups.exists()) {
            carpetaBackups.mkdirs();
        }

        // 1. Crear respaldo preventivo con timestamp antes de tocar nada
        File respaldoPreventivo = new File(carpetaBackups,
                "almacen_pre_restore_" + LocalDateTime.now().format(FMT_PRE_RESTORE) + ".db");
        if (archivoDestino.exists()) {
            try {
                Connection conn = obtenerConexion();
                String rutaEscapada = respaldoPreventivo.getAbsolutePath().replace("'", "''");
                try (Statement st = conn.createStatement()) {
                    st.execute("VACUUM INTO '" + rutaEscapada + "'");
                }
            } catch (Exception exPrev) {
                LOGGER.error("No se pudo generar el respaldo preventivo antes de restaurar", exPrev);
                return "ERROR: No se pudo crear el respaldo preventivo de seguridad antes de restaurar: "
                        + exPrev.getMessage();
            }
        }

        // 2. Cerrar la conexión actual (sin volver a pisar el backup diario) y limpiar archivos WAL/SHM
        cerrarConexionSinBackup();
        File archivoWal = new File(carpetaDatos, "almacen_local.db-wal");
        File archivoShm = new File(carpetaDatos, "almacen_local.db-shm");
        File archivoTempRestore = new File(carpetaDatos, "almacen_local.db.restore.tmp");

        try {
            Files.deleteIfExists(archivoWal.toPath());
            Files.deleteIfExists(archivoShm.toPath());
            Files.copy(archivoBackup.toPath(), archivoTempRestore.toPath(), StandardCopyOption.REPLACE_EXISTING);
            Files.move(archivoTempRestore.toPath(), archivoDestino.toPath(), StandardCopyOption.REPLACE_EXISTING);

            // 3. Reabrir conexión y aplicar migraciones no destructivas si el backup era de una versión anterior
            inicializarBaseDeDatos();
            LOGGER.info("Backup restaurado correctamente desde {}", archivoBackup.getAbsolutePath());
            return "OK: Backup restaurado con éxito.\nRespaldo preventivo guardado en:\n"
                    + respaldoPreventivo.getAbsolutePath();
        } catch (Exception exRestore) {
            LOGGER.error("Fallo al restaurar backup, revirtiendo a respaldo preventivo", exRestore);
            try {
                cerrarConexionSinBackup();
                Files.deleteIfExists(archivoTempRestore.toPath());
                Files.deleteIfExists(archivoWal.toPath());
                Files.deleteIfExists(archivoShm.toPath());
                if (respaldoPreventivo.exists()) {
                    Files.copy(respaldoPreventivo.toPath(), archivoDestino.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                inicializarBaseDeDatos();
            } catch (Exception exRollback) {
                LOGGER.error("Error crítico al revertir restauración fallida", exRollback);
            }
            return "ERROR: No se pudo restaurar el backup (se mantuvo intacta la base anterior): "
                    + exRestore.getMessage();
        }
    }

    private static Map<String, List<String>> construirEsquemaMinimoObligatorio() {
        Map<String, List<String>> req = new HashMap<>();
        req.put("PRODUCTO", Arrays.asList("codigo_barras", "nombre", "categoria", "precio_unitario", "stock_actual"));
        req.put("CLIENTE_DEUDOR", Arrays.asList("id_cliente", "nombre_completo"));
        req.put("VENTA", Arrays.asList("id_venta", "fecha_hora", "monto_total", "metodo_pago"));
        req.put("DETALLE_VENTA", Arrays.asList("id_detalle", "id_venta", "codigo_barras", "cantidad", "subtotal"));
        req.put("PAGO_DEUDA", Arrays.asList("id_pago", "id_cliente", "monto_entregado"));
        req.put("IMPUTACION_PAGO_TICKET", Arrays.asList("id_pago", "id_venta", "monto_aplicado"));
        req.put("MOVIMIENTO_STOCK", Arrays.asList("codigo_barras", "cantidad_agregada"));
        return req;
    }

    private static void cerrarConexionSinBackup() {
        try {
            if (conexionUnica != null && !conexionUnica.isClosed()) {
                if ("SQLITE".equals(motorActivo)) {
                    try (Statement stWal = conexionUnica.createStatement()) {
                        stWal.execute("PRAGMA wal_checkpoint(TRUNCATE);");
                    } catch (SQLException exIgnorado) {
                        // Continuar cierre
                    }
                }
                conexionUnica.close();
            }
            conexionUnica = null;
        } catch (SQLException ex) {
            LOGGER.warn("Aviso al cerrar conexión previa a restauración: {}", ex.getMessage());
            conexionUnica = null;
        }
    }

    private static void replicarBackupEnCarpetaExterna(File archivoLocal, String nombreDia) {
        if (rutaBackupExterno == null || rutaBackupExterno.isEmpty() || archivoLocal == null || !archivoLocal.exists()) {
            return;
        }
        try {
            File dirExterno = new File(rutaBackupExterno);
            if (!dirExterno.exists() && !dirExterno.mkdirs()) {
                LOGGER.warn("No se pudo acceder a la carpeta de backup externo: {}", rutaBackupExterno);
                return;
            }
            File destinoExt = new File(dirExterno, nombreDia);
            File tempExt = new File(dirExterno, nombreDia + ".tmp");
            Files.copy(archivoLocal.toPath(), tempExt.toPath(), StandardCopyOption.REPLACE_EXISTING);
            Files.move(tempExt.toPath(), destinoExt.toPath(), StandardCopyOption.REPLACE_EXISTING);
            rotarBackupsAntiguos(dirExterno);
            LOGGER.info("Backup externo replicado en {}", destinoExt.getAbsolutePath());
        } catch (Exception ex) {
            LOGGER.warn("Aviso al replicar backup en carpeta externa '{}': {}", rutaBackupExterno, ex.getMessage());
        }
    }

    private static void sembrarUsuarioAdminInicial(Connection conn) {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM USUARIO")) {
            if (rs.next() && rs.getInt(1) > 0) {
                return;
            }
        } catch (SQLException ex) {
            LOGGER.warn("No se pudo consultar tabla USUARIO: {}", ex.getMessage());
            return;
        }

        String salt = PasswordUtil.generarSaltBase64();
        String hash = PasswordUtil.hashearPassword("admin123".toCharArray(), salt);
        String sql = "INSERT INTO USUARIO (username, nombre_completo, rol, password_hash, password_salt, "
                   + "activo, debe_cambiar_clave, creado_en) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, "admin");
            ps.setString(2, "Administrador");
            ps.setString(3, "ADMIN");
            ps.setString(4, hash);
            ps.setString(5, salt);
            ps.setBoolean(6, true);
            ps.setBoolean(7, true);
            ps.setTimestamp(8, new Timestamp(System.currentTimeMillis()));
            ps.executeUpdate();
            LOGGER.info("Usuario administrador inicial 'admin' creado correctamente.");
        } catch (SQLException ex) {
            LOGGER.warn("No se pudo crear el usuario administrador inicial: {}", ex.getMessage());
        }
    }

    private static void sembrarPromocionesIniciales(Connection conn) {
        try (PreparedStatement psCheck = conn.prepareStatement(
                "SELECT valor FROM CONFIGURACION_NEGOCIO WHERE clave = 'promos_inicializadas'");
             ResultSet rs = psCheck.executeQuery()) {
            if (rs.next()) {
                return;
            }
        } catch (SQLException ex) {
            return;
        }

        try (Statement stCount = conn.createStatement();
             ResultSet rsCount = stCount.executeQuery("SELECT COUNT(*) FROM PROMOCION_CATEGORIA")) {
            int existentes = rsCount.next() ? rsCount.getInt(1) : 0;
            if (existentes == 0) {
                String sqlIns = "INSERT INTO PROMOCION_CATEGORIA (categoria, cantidad_minima, porcentaje_descuento, activa) "
                              + "VALUES (?, ?, ?, ?)";
                try (PreparedStatement psIns = conn.prepareStatement(sqlIns)) {
                    psIns.setString(1, "Higiene");
                    psIns.setInt(2, 4);
                    psIns.setDouble(3, 8.00);
                    psIns.setBoolean(4, true);
                    psIns.executeUpdate();

                    psIns.setString(1, "Galletitas");
                    psIns.setInt(2, 3);
                    psIns.setDouble(3, 8.00);
                    psIns.setBoolean(4, true);
                    psIns.executeUpdate();
                }
            }
            try (PreparedStatement psFlag = conn.prepareStatement(
                    "INSERT INTO CONFIGURACION_NEGOCIO (clave, valor) VALUES ('promos_inicializadas', 'true')")) {
                psFlag.executeUpdate();
            }
        } catch (SQLException ex) {
            LOGGER.warn("Aviso al sembrar promociones iniciales: {}", ex.getMessage());
        }
    }

    private static void cargarRutaBackupExternoDesdeBD(Connection conn) {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT valor FROM CONFIGURACION_NEGOCIO WHERE clave = 'ruta_backup_externo'");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                rutaBackupExterno = rs.getString("valor") != null ? rs.getString("valor").trim() : "";
            }
        } catch (SQLException exIgnorado) {
            // Si aún no está configurada, mantener vacío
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
        intentarEjecutarDdl(stmt, sql);
    }

    private static boolean intentarEjecutarDdl(Statement stmt, String sql) {
        try {
            stmt.execute(sql);
            return true;
        } catch (SQLException exIgnorado) {
            return false;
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
                        LOGGER.debug("Checkpoint WAL omitido al cerrar: {}", exWal.getMessage());
                    }
                } else if ("HSQLDB".equals(motorActivo)) {
                    try (Statement st = conexionUnica.createStatement()) {
                        st.execute("SHUTDOWN");
                    }
                }
                conexionUnica.close();
                LOGGER.info("Conexión a base de datos cerrada correctamente.");
            }
            conexionUnica = null;
        } catch (SQLException e) {
            LOGGER.warn("Aviso al cerrar la base de datos: {}", e.getMessage());
        }
    }
}
