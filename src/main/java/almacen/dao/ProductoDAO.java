package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.ModoAjustePrecio;
import almacen.modelo.Producto;
import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * DAO encargado de todas las operaciones SQL sobre la tabla PRODUCTO y el
 * registro
 * transaccional de auditoría en MOVIMIENTO_STOCK, con precisión
 * {@link BigDecimal}
 * y persistencia explícita de {@code es_pesable}.
 */
public class ProductoDAO {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProductoDAO.class);

    public Producto buscarPorCodigoBarras(String codigoBarras) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return null;
        }
        try {
            Connection conn = ConexionBD.obtenerConexion();
            return buscarPorCodigoBarrasEnConexion(conn, codigoBarras);
        } catch (SQLException e) {
            LOGGER.error("Error al buscar producto por código de barras '{}'", codigoBarras, e);
            return null;
        }
    }

    public Producto buscarPorCodigoBarrasEnConexion(Connection conn, String codigoBarras) throws SQLException {
        String sql = "SELECT codigo_barras, nombre, categoria, precio_unitario, stock_actual, "
                + "stock_minimo, es_pesable, activo FROM PRODUCTO WHERE codigo_barras = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, codigoBarras.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapearProducto(rs);
                }
            }
        }
        return null;
    }

    public List<Producto> listarTodos() {
        List<Producto> lista = new ArrayList<>();
        String sql = "SELECT codigo_barras, nombre, categoria, precio_unitario, stock_actual, "
                + "stock_minimo, es_pesable, activo FROM PRODUCTO WHERE activo = TRUE ORDER BY nombre ASC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                    ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapearProducto(rs));
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al listar catálogo de productos", e);
        }
        return lista;
    }

    /**
     * Busca si existe otro producto activo con el mismo nombre exacto (ignorando
     * mayúsculas y espacios)
     * bajo un código de barras diferente, para prevenir u ordenar duplicados con
     * precios distintos.
     */
    public Producto buscarActivoPorNombreExacto(String nombre, String excluirCodigoBarras) {
        if (nombre == null || nombre.trim().isEmpty()) {
            return null;
        }
        String excluir = excluirCodigoBarras != null ? excluirCodigoBarras.trim() : "";
        String sql = "SELECT codigo_barras, nombre, categoria, precio_unitario, stock_actual, "
                + "stock_minimo, es_pesable, activo FROM PRODUCTO "
                + "WHERE activo = TRUE AND LOWER(TRIM(nombre)) = LOWER(TRIM(?)) AND codigo_barras <> ? "
                + "LIMIT 1";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, nombre.trim());
                ps.setString(2, excluir);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return mapearProducto(rs);
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al verificar duplicado por nombre '{}'", nombre, e);
        }
        return null;
    }

    public boolean insertarProducto(Producto producto) {
        try {
            Connection conn = ConexionBD.obtenerConexion();
            return insertarProductoEnConexion(conn, producto);
        } catch (SQLException e) {
            LOGGER.error("Error al insertar producto '{}'", producto.getCodigoBarras(), e);
            return false;
        }
    }

    public boolean insertarProductoEnConexion(Connection conn, Producto producto) throws SQLException {
        String sql = "INSERT INTO PRODUCTO (codigo_barras, nombre, categoria, precio_unitario, "
                + "stock_actual, stock_minimo, es_pesable, activo) VALUES (?, ?, ?, ?, ?, ?, ?, TRUE)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, producto.getCodigoBarras().trim());
            ps.setString(2, producto.getNombre().trim());
            ps.setString(3, producto.getCategoria().trim());
            ps.setDouble(4, producto.getPrecioUnitarioDecimal().doubleValue());
            ps.setDouble(5, producto.getStockActualDecimal().doubleValue());
            ps.setDouble(6, producto.getStockMinimoDecimal().doubleValue());
            ps.setBoolean(7, producto.esProductoPesable());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean actualizarProducto(Producto producto) {
        try {
            Connection conn = ConexionBD.obtenerConexion();
            return actualizarProductoEnConexion(conn, producto);
        } catch (SQLException e) {
            LOGGER.error("Error al actualizar producto '{}'", producto.getCodigoBarras(), e);
            return false;
        }
    }

    public boolean actualizarProductoEnConexion(Connection conn, Producto producto) throws SQLException {
        String sql = "UPDATE PRODUCTO SET nombre = ?, categoria = ?, precio_unitario = ?, "
                + "stock_actual = ?, stock_minimo = ?, es_pesable = ?, activo = ? WHERE codigo_barras = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, producto.getNombre().trim());
            ps.setString(2, producto.getCategoria().trim());
            ps.setDouble(3, producto.getPrecioUnitarioDecimal().doubleValue());
            ps.setDouble(4, producto.getStockActualDecimal().doubleValue());
            ps.setDouble(5, producto.getStockMinimoDecimal().doubleValue());
            ps.setBoolean(6, producto.esProductoPesable());
            ps.setBoolean(7, producto.isActivo());
            ps.setString(8, producto.getCodigoBarras().trim());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Realiza la baja lógica transaccional (ACID) de un producto activo:
     * marca {@code activo = FALSE} preservando intactas las ventas históricas y
     * claves foráneas,
     * y registra una traza auditable en {@code MOVIMIENTO_STOCK} con origen
     * {@code BAJA_PRODUCTO}.
     */
    public boolean darDeBajaProductoTransaccional(String codigoBarras, String motivo, String usuario) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return false;
        }
        String codigoLimpio = codigoBarras.trim();
        String obs = "Baja por " + ((usuario != null && !usuario.trim().isEmpty()) ? usuario.trim() : "sistema")
                + ": " + (motivo != null ? motivo.trim() : "");
        if (obs.length() > 195) {
            obs = obs.substring(0, 195);
        }

        Connection conn = null;
        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);

            String sqlBaja = "UPDATE PRODUCTO SET activo = FALSE WHERE codigo_barras = ? AND activo = TRUE";
            int filas;
            try (PreparedStatement psBaja = conn.prepareStatement(sqlBaja)) {
                psBaja.setString(1, codigoLimpio);
                filas = psBaja.executeUpdate();
            }
            if (filas <= 0) {
                conn.rollback();
                conn.setAutoCommit(true);
                return false;
            }

            String sqlAudit = "INSERT INTO MOVIMIENTO_STOCK (codigo_barras, fecha_hora, cantidad_agregada, origen, observacion) "
                    + "VALUES (?, ?, 0.0000, 'BAJA_PRODUCTO', ?)";
            try (PreparedStatement psAudit = conn.prepareStatement(sqlAudit)) {
                psAudit.setString(1, codigoLimpio);
                psAudit.setTimestamp(2, new Timestamp(System.currentTimeMillis()));
                psAudit.setString(3, obs);
                psAudit.executeUpdate();
            }

            conn.commit();
            conn.setAutoCommit(true);
            return true;
        } catch (SQLException e) {
            LOGGER.error("Error transaccional al dar de baja producto '{}'", codigoLimpio, e);
            revertirSilencioso(conn);
            return false;
        }
    }

    /**
     * Actualiza masivamente de forma transaccional el precio unitario de todos los
     * productos activos
     * de una categoría usando aritmética decimal exacta ({@link BigDecimal}).
     */
    public int actualizarPreciosPorCategoria(String categoria, double porcentaje, boolean aumentar) {
        if (categoria == null || categoria.trim().isEmpty()
                || Double.isNaN(porcentaje) || Double.isInfinite(porcentaje) || porcentaje <= 0.0) {
            return -1;
        }
        BigDecimal pctDecimal = BigDecimal.valueOf(porcentaje);
        if (!aumentar && pctDecimal.compareTo(MonedaUtil.CIEN) >= 0) {
            return -1;
        }

        String sqlSelect = "SELECT codigo_barras, precio_unitario FROM PRODUCTO "
                + "WHERE activo = TRUE AND LOWER(TRIM(categoria)) = LOWER(TRIM(?))";
        String sqlUpdate = "UPDATE PRODUCTO SET precio_unitario = ? WHERE codigo_barras = ?";

        Connection conn = null;
        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);

            List<String> codigos = new ArrayList<>();
            List<BigDecimal> nuevosPrecios = new ArrayList<>();

            try (PreparedStatement psSel = conn.prepareStatement(sqlSelect)) {
                psSel.setString(1, categoria.trim());
                try (ResultSet rs = psSel.executeQuery()) {
                    while (rs.next()) {
                        String cod = rs.getString("codigo_barras");
                        BigDecimal precioActual = MonedaUtil.redondearMoneda(rs.getDouble("precio_unitario"));
                        BigDecimal nuevoPrecio = MonedaUtil.aplicarAjustePorcentual(precioActual, pctDecimal, aumentar);
                        if (nuevoPrecio.compareTo(BigDecimal.ZERO) <= 0) {
                            conn.rollback();
                            conn.setAutoCommit(true);
                            return -1;
                        }
                        codigos.add(cod);
                        nuevosPrecios.add(nuevoPrecio);
                    }
                }
            }

            int actualizados = 0;
            try (PreparedStatement psUpd = conn.prepareStatement(sqlUpdate)) {
                for (int i = 0; i < codigos.size(); i++) {
                    psUpd.setDouble(1, nuevosPrecios.get(i).doubleValue());
                    psUpd.setString(2, codigos.get(i));
                    actualizados += psUpd.executeUpdate();
                }
            }

            conn.commit();
            conn.setAutoCommit(true);
            return actualizados;
        } catch (SQLException e) {
            LOGGER.error("Error al actualizar precios por categoría '{}'", categoria, e);
            revertirSilencioso(conn);
            return -1;
        }
    }

    /**
     * Aplica de forma transaccional (ACID) un ajuste por monto fijo (+$, -$ o
     * precio fijo =$)
     * sobre un conjunto seleccionado de productos similares (ej. todas las
     * variedades de una misma línea).
     * Si algún precio resultante fuera menor o igual a $0.00, revierte todo el lote
     * devolviendo -1.
     */
    public int actualizarPreciosMontoFijoEnLote(List<String> codigosBarras, double monto, ModoAjustePrecio modo) {
        if (codigosBarras == null || codigosBarras.isEmpty() || modo == null
                || Double.isNaN(monto) || Double.isInfinite(monto) || monto <= 0.0) {
            return -1;
        }

        BigDecimal montoDecimal = MonedaUtil.redondearMoneda(monto);
        if (montoDecimal.compareTo(BigDecimal.ZERO) <= 0) {
            return -1;
        }

        Set<String> codigosUnicos = new LinkedHashSet<>();
        for (int i = 0; i < codigosBarras.size(); i++) {
            String c = codigosBarras.get(i);
            if (c != null && !c.trim().isEmpty()) {
                codigosUnicos.add(c.trim());
            }
        }
        if (codigosUnicos.isEmpty()) {
            return -1;
        }

        String sqlUpdate = "UPDATE PRODUCTO SET precio_unitario = ? WHERE codigo_barras = ? AND activo = TRUE";
        Connection conn = null;
        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);

            List<String> listaCodigos = new ArrayList<>(codigosUnicos.size());
            List<BigDecimal> nuevosPrecios = new ArrayList<>(codigosUnicos.size());

            for (String cod : codigosUnicos) {
                Producto p = buscarPorCodigoBarrasEnConexion(conn, cod);
                if (p == null || !p.isActivo()) {
                    continue;
                }
                BigDecimal actual = p.getPrecioUnitarioDecimal();
                BigDecimal calculado;
                if (modo == ModoAjustePrecio.SUMAR_MONTO) {
                    calculado = MonedaUtil.redondearMoneda(actual.add(montoDecimal));
                } else if (modo == ModoAjustePrecio.RESTAR_MONTO) {
                    calculado = MonedaUtil.redondearMoneda(actual.subtract(montoDecimal));
                } else {
                    calculado = montoDecimal;
                }

                if (calculado.compareTo(BigDecimal.ZERO) <= 0) {
                    conn.rollback();
                    conn.setAutoCommit(true);
                    return -1;
                }
                listaCodigos.add(cod);
                nuevosPrecios.add(calculado);
            }

            int actualizados = 0;
            try (PreparedStatement psUpd = conn.prepareStatement(sqlUpdate)) {
                for (int i = 0; i < listaCodigos.size(); i++) {
                    psUpd.setDouble(1, nuevosPrecios.get(i).doubleValue());
                    psUpd.setString(2, listaCodigos.get(i));
                    actualizados += psUpd.executeUpdate();
                }
            }

            conn.commit();
            conn.setAutoCommit(true);
            return actualizados;
        } catch (SQLException e) {
            LOGGER.error("Error en actualización masiva por monto fijo ({})", modo, e);
            revertirSilencioso(conn);
            return -1;
        }
    }

    /**
     * Suma stock y registra el movimiento de auditoría dentro de una única
     * transacción SQL atómica.
     */
    public boolean sumarStock(String codigoBarras, double cantidadASumar, String origen, String observacion) {
        Connection conn = null;
        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);
            boolean ok = sumarStockEnConexion(conn, codigoBarras, MonedaUtil.redondearPeso(cantidadASumar), origen,
                    observacion);
            if (ok) {
                conn.commit();
                conn.setAutoCommit(true);
                return true;
            }
            conn.rollback();
            conn.setAutoCommit(true);
            return false;
        } catch (SQLException e) {
            LOGGER.error("Error transaccional al sumar stock al código '{}'", codigoBarras, e);
            revertirSilencioso(conn);
            return false;
        }
    }

    public boolean sumarStockEnConexion(Connection conn, String codigoBarras, BigDecimal cantidadASumar,
            String origen, String observacion) throws SQLException {
        BigDecimal cantExacta = MonedaUtil.redondearPeso(cantidadASumar);
        if (cantExacta.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        String sqlUpdate = "UPDATE PRODUCTO SET stock_actual = ROUND(stock_actual + ?, 4) WHERE codigo_barras = ?";
        String sqlMov = "INSERT INTO MOVIMIENTO_STOCK (codigo_barras, fecha_hora, cantidad_agregada, origen, observacion) "
                + "VALUES (?, ?, ?, ?, ?)";

        int filas;
        try (PreparedStatement psUpd = conn.prepareStatement(sqlUpdate)) {
            psUpd.setDouble(1, cantExacta.doubleValue());
            psUpd.setString(2, codigoBarras.trim());
            filas = psUpd.executeUpdate();
        }

        if (filas <= 0) {
            return false;
        }

        try (PreparedStatement psMov = conn.prepareStatement(sqlMov)) {
            psMov.setString(1, codigoBarras.trim());
            psMov.setTimestamp(2, new Timestamp(System.currentTimeMillis()));
            psMov.setDouble(3, cantExacta.doubleValue());
            psMov.setString(4, origen);
            psMov.setString(5, observacion);
            psMov.executeUpdate();
        }
        return true;
    }

    public boolean descontarStockTransaccional(Connection connTransaccional, String codigoBarras,
            BigDecimal cantidadADescontar) throws SQLException {
        BigDecimal cantidadExacta = MonedaUtil.redondearPeso(cantidadADescontar);
        String sql = "UPDATE PRODUCTO SET stock_actual = ROUND(stock_actual - ?, 4) "
                + "WHERE codigo_barras = ? AND (stock_actual + 0.0001) >= ?";
        try (PreparedStatement ps = connTransaccional.prepareStatement(sql)) {
            ps.setDouble(1, cantidadExacta.doubleValue());
            ps.setString(2, codigoBarras.trim());
            ps.setDouble(3, cantidadExacta.doubleValue());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean descontarStockTransaccional(Connection connTransaccional, String codigoBarras,
            double cantidadADescontar) throws SQLException {
        return descontarStockTransaccional(connTransaccional, codigoBarras,
                MonedaUtil.redondearPeso(cantidadADescontar));
    }

    private Producto mapearProducto(ResultSet rs) throws SQLException {
        return new Producto(
                rs.getString("codigo_barras"),
                rs.getString("nombre"),
                rs.getString("categoria"),
                MonedaUtil.redondearMoneda(rs.getDouble("precio_unitario")),
                MonedaUtil.redondearPeso(rs.getDouble("stock_actual")),
                MonedaUtil.redondearPeso(rs.getDouble("stock_minimo")),
                rs.getBoolean("es_pesable"),
                rs.getBoolean("activo")
        );
    }

    private void revertirSilencioso(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
                conn.setAutoCommit(true);
            } catch (SQLException exRoll) {
                LOGGER.error("Error al ejecutar rollback en ProductoDAO", exRoll);
            }
        }
    }
}
