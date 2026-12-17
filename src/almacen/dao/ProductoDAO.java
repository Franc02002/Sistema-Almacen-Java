package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.Producto;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO (Data Access Object) encargado de todas las operaciones SQL sobre la tabla PRODUCTO
 * y el registro de auditoría en MOVIMIENTO_STOCK.
 * Soporta tanto stock entero (unidades) como stock fraccionario en Kilos (productos pesables).
 */
public class ProductoDAO {

    public Producto buscarPorCodigoBarras(String codigoBarras) {
        if (codigoBarras == null || codigoBarras.trim().isEmpty()) {
            return null;
        }
        try {
            Connection conn = ConexionBD.obtenerConexion();
            return buscarPorCodigoBarrasEnConexion(conn, codigoBarras);
        } catch (SQLException e) {
            System.err.println("Error al buscar producto por código de barras: " + e.getMessage());
            return null;
        }
    }

    /**
     * Consulta un producto reutilizando una conexión activa (por ejemplo, dentro de una transacción).
     */
    public Producto buscarPorCodigoBarrasEnConexion(Connection conn, String codigoBarras) throws SQLException {
        Producto encontrado = null;
        String sql = "SELECT codigo_barras, nombre, categoria, precio_unitario, stock_actual, stock_minimo, activo "
                   + "FROM PRODUCTO WHERE codigo_barras = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, codigoBarras.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    encontrado = new Producto(
                            rs.getString("codigo_barras"),
                            rs.getString("nombre"),
                            rs.getString("categoria"),
                            rs.getDouble("precio_unitario"),
                            rs.getDouble("stock_actual"),
                            rs.getDouble("stock_minimo"),
                            rs.getBoolean("activo")
                    );
                }
            }
        }
        return encontrado;
    }

    public List<Producto> listarTodos() {
        List<Producto> lista = new ArrayList<>();
        String sql = "SELECT codigo_barras, nombre, categoria, precio_unitario, stock_actual, stock_minimo, activo "
                   + "FROM PRODUCTO WHERE activo = TRUE ORDER BY nombre ASC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Producto p = new Producto(
                            rs.getString("codigo_barras"),
                            rs.getString("nombre"),
                            rs.getString("categoria"),
                            rs.getDouble("precio_unitario"),
                            rs.getDouble("stock_actual"),
                            rs.getDouble("stock_minimo"),
                            rs.getBoolean("activo")
                    );
                    lista.add(p);
                }
            }
        } catch (SQLException e) {
            System.err.println("Error al listar catálogo de productos: " + e.getMessage());
        }
        return lista;
    }

    public boolean insertarProducto(Producto producto) {
        String sql = "INSERT INTO PRODUCTO (codigo_barras, nombre, categoria, precio_unitario, stock_actual, stock_minimo, activo) "
                   + "VALUES (?, ?, ?, ?, ?, ?, TRUE)";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, producto.getCodigoBarras().trim());
                ps.setString(2, producto.getNombre().trim());
                ps.setString(3, producto.getCategoria().trim());
                ps.setDouble(4, producto.getPrecioUnitario());
                ps.setDouble(5, producto.getStockActual());
                ps.setDouble(6, producto.getStockMinimo());
                return ps.executeUpdate() > 0;
            }
        } catch (SQLException e) {
            System.err.println("Error al insertar producto: " + e.getMessage());
            return false;
        }
    }

    public boolean actualizarProducto(Producto producto) {
        String sql = "UPDATE PRODUCTO SET nombre = ?, categoria = ?, precio_unitario = ?, "
                   + "stock_actual = ?, stock_minimo = ? WHERE codigo_barras = ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, producto.getNombre().trim());
                ps.setString(2, producto.getCategoria().trim());
                ps.setDouble(3, producto.getPrecioUnitario());
                ps.setDouble(4, producto.getStockActual());
                ps.setDouble(5, producto.getStockMinimo());
                ps.setString(6, producto.getCodigoBarras().trim());
                return ps.executeUpdate() > 0;
            }
        } catch (SQLException e) {
            System.err.println("Error al actualizar producto: " + e.getMessage());
            return false;
        }
    }

    /**
     * Actualiza masivamente en la base de datos el precio unitario de todos los productos activos
     * de una categoría determinada aplicando un porcentaje de aumento o disminución de forma
     * transaccional, validando que ningún precio resultante sea negativo o menor o igual a $0.00.
     *
     * @param categoria  Categoría seleccionada.
     * @param porcentaje Porcentaje numérico positivo a aplicar.
     * @param aumentar   true si el porcentaje aumenta el precio, false si lo disminuye.
     * @return Cantidad de productos actualizados (>= 0), o -1 si la validación o transacción falla.
     */
    public int actualizarPreciosPorCategoria(String categoria, double porcentaje, boolean aumentar) {
        if (categoria == null || categoria.trim().isEmpty() || porcentaje <= 0.0) {
            return -1;
        }
        if (!aumentar && porcentaje >= 100.0) {
            return -1;
        }

        double factor = aumentar ? (1.0 + (porcentaje / 100.0)) : (1.0 - (porcentaje / 100.0));
        if (factor <= 0.0) {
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
            List<Double> nuevosPrecios = new ArrayList<>();

            try (PreparedStatement psSel = conn.prepareStatement(sqlSelect)) {
                psSel.setString(1, categoria.trim());
                try (ResultSet rs = psSel.executeQuery()) {
                    while (rs.next()) {
                        String cod = rs.getString("codigo_barras");
                        double precioActual = rs.getDouble("precio_unitario");
                        double nuevoPrecio = Math.round((precioActual * factor) * 100.0) / 100.0;
                        if (nuevoPrecio <= 0.0) {
                            conn.rollback();
                            conn.setAutoCommit(true);
                            return -1;
                        }
                        codigos.add(cod);
                        nuevosPrecios.add(Double.valueOf(nuevoPrecio));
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
            System.err.println("Error al actualizar precios por categoría: " + e.getMessage());
            if (conn != null) {
                try {
                    conn.rollback();
                    conn.setAutoCommit(true);
                } catch (SQLException exRoll) {
                    System.err.println("Error en rollback de actualización masiva de precios: " + exRoll.getMessage());
                }
            }
            return -1;
        }
    }

    public boolean sumarStock(String codigoBarras, double cantidadASumar, String origen, String observacion) {
        String sqlUpdate = "UPDATE PRODUCTO SET stock_actual = ROUND(stock_actual + ?, 4) WHERE codigo_barras = ?";
        String sqlMov = "INSERT INTO MOVIMIENTO_STOCK (codigo_barras, fecha_hora, cantidad_agregada, origen, observacion) "
                      + "VALUES (?, ?, ?, ?, ?)";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            int filas;
            try (PreparedStatement psUpd = conn.prepareStatement(sqlUpdate)) {
                psUpd.setDouble(1, cantidadASumar);
                psUpd.setString(2, codigoBarras.trim());
                filas = psUpd.executeUpdate();
            }

            if (filas > 0) {
                try (PreparedStatement psMov = conn.prepareStatement(sqlMov)) {
                    psMov.setString(1, codigoBarras.trim());
                    psMov.setTimestamp(2, new Timestamp(System.currentTimeMillis()));
                    psMov.setDouble(3, cantidadASumar);
                    psMov.setString(4, origen);
                    psMov.setString(5, observacion);
                    psMov.executeUpdate();
                }
                return true;
            }
            return false;
        } catch (SQLException e) {
            System.err.println("Error al sumar stock: " + e.getMessage());
            return false;
        }
    }

    /**
     * Descuenta unidades o fracciones de kilo del stock de un producto dentro de la transacción SQL
     * de una venta. Verifica de forma atómica que el stock resultante nunca quede negativo
     * (con margen de tolerancia de punto flotante de 0.0001 Kg).
     */
    public boolean descontarStockTransaccional(Connection connTransaccional, String codigoBarras,
                                               double cantidadADescontar) throws SQLException {
        double cantidadExacta = Math.round(cantidadADescontar * 10000.0) / 10000.0;
        String sql = "UPDATE PRODUCTO SET stock_actual = ROUND(stock_actual - ?, 4) "
                   + "WHERE codigo_barras = ? AND (stock_actual + 0.0001) >= ?";
        try (PreparedStatement ps = connTransaccional.prepareStatement(sql)) {
            ps.setDouble(1, cantidadExacta);
            ps.setString(2, codigoBarras.trim());
            ps.setDouble(3, cantidadExacta);
            return ps.executeUpdate() > 0;
        }
    }
}
